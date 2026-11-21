package dev.xcrafttm.xcframe.common.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.model.MediaType;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.common.protocol.packet.EditResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameAddPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameEditPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameRemovePacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameSyncPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameUpdatePacket;
import dev.xcrafttm.xcframe.common.protocol.packet.HelloPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryListPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryRequestPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.MediaChunkPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.MediaRequestPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadBeginPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadChunkPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadEndPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.WelcomePacket;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PacketsTest {

    private static final String HASH = "a".repeat(64);
    private static final UUID ID = UUID.fromString("12345678-1234-1234-1234-123456789abc");

    static FrameData frame() {
        return new FrameData(ID, "minecraft:overworld", 10, 64, -20, Facing.NORTH, 1, 8f, 4.5f, 0.5f, -1f, HASH,
                "cat", MediaType.GIF, 1920, 1080, 1_700_000_000_000L, FitMode.FILL, true,
                TextureFilter.SHARP, false);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Packet> T roundTrip(T packet) {
        byte[] bytes = Packets.encode(packet);
        return (T) Packets.decode((PacketType<T>) packet.type(), bytes);
    }

    @Test
    void everyPacketRoundTrips() {
        List<Packet> packets = List.of(
                new HelloPacket("1.0.0", 16384),
                new WelcomePacket(123456789L, 2048, 65536, 24576, true, 10_000_000L, "https://img.example.com/media/"),
                new FrameSyncPacket("minecraft:the_nether", List.of(frame(), frame().withEditable(true))),
                new FrameAddPacket(frame()),
                new FrameUpdatePacket(frame()),
                new FrameRemovePacket(ID),
                new MediaRequestPacket(HASH),
                new UploadBeginPacket(7, "cat.gif", 12345, HASH),
                new UploadEndPacket(7),
                new UploadResultPacket(7, true, "Uploaded", HASH, "cat"),
                new UploadResultPacket(8, false, "Too big", "", ""),
                new FrameEditPacket(ID, false, "https://example.com/a.png", 3, 2, 0.5f, 1, 2, FitMode.FIT, true,
                        TextureFilter.SMOOTH),
                FrameEditPacket.delete(ID),
                new EditResultPacket(ID, false, "No permission"),
                new LibraryRequestPacket("cat"),
                new LibraryListPacket(List.of(new LibraryListPacket.Entry(HASH, "cat", MediaType.PNG, 10, 20))));
        Set<PacketType<?>> covered = new HashSet<>();
        for (Packet packet : packets) {
            assertEquals(packet, roundTrip(packet), packet.type().name());
            covered.add(packet.type());
        }
        // Byte-array records compare by identity, so check those two by hand.
        MediaChunkPacket chunk = roundTrip(new MediaChunkPacket(HASH, 3, 9, 600_000, new byte[]{1, 2, 3}));
        assertEquals(3, chunk.index());
        assertEquals(9, chunk.total());
        assertArrayEquals(new byte[]{1, 2, 3}, chunk.data());
        UploadChunkPacket upload = roundTrip(new UploadChunkPacket(7, 2, new byte[]{9, 8}));
        assertArrayEquals(new byte[]{9, 8}, upload.data());
        covered.add(Packets.MEDIA_CHUNK);
        covered.add(Packets.UPLOAD_CHUNK);
        assertEquals(Set.copyOf(Packets.ALL), covered, "every packet type has a round-trip test");
    }

    @Test
    void wrongProtocolVersionIsReported() {
        byte[] bytes = new PacketWriter(8).writeVarInt(XCFrameConstants.PROTOCOL_VERSION + 1)
                .writeString("x").writeVarInt(1).toByteArray();
        ProtocolMismatchException e = assertThrows(ProtocolMismatchException.class,
                () -> Packets.decode(Packets.HELLO, bytes));
        assertEquals(XCFrameConstants.PROTOCOL_VERSION + 1, e.remoteVersion());
    }

    @Test
    void trailingBytesAndBadHashesAreRejected() {
        byte[] good = Packets.encode(new FrameRemovePacket(ID));
        byte[] longer = java.util.Arrays.copyOf(good, good.length + 1);
        assertThrows(ProtocolException.class, () -> Packets.decode(Packets.FRAME_REMOVE, longer));
        byte[] badHash = Packets.encode(new MediaRequestPacket("Z".repeat(64)));
        assertThrows(ProtocolException.class, () -> Packets.decode(Packets.MEDIA_REQUEST, badHash));
    }

    @Test
    void chunkSizesFitTheVanillaLimits() {
        byte[] media = Packets.encode(new MediaChunkPacket(HASH, 99999, 99999, Long.MAX_VALUE,
                new byte[XCFrameConstants.MEDIA_CHUNK_SIZE]));
        assertEquals(true, media.length < XCFrameConstants.MAX_CLIENTBOUND_PAYLOAD);
        byte[] upload = Packets.encode(new UploadChunkPacket(Integer.MAX_VALUE, Integer.MAX_VALUE,
                new byte[XCFrameConstants.UPLOAD_CHUNK_SIZE]));
        assertEquals(true, upload.length < XCFrameConstants.MAX_SERVERBOUND_PAYLOAD);
    }

    @Test
    void oversizedPayloadIsRejectedOnEncode() {
        assertThrows(ProtocolException.class,
                () -> Packets.encode(new UploadChunkPacket(1, 1, new byte[XCFrameConstants.MAX_SERVERBOUND_PAYLOAD])));
    }
}
