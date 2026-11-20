package dev.xcrafttm.xcframe.common.protocol;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * All XCFrame channels and the payload framing: {@code [VarInt protocol version][packet body]}.
 */
public final class Packets {

    public static final PacketType<HelloPacket> HELLO =
            type("hello", Direction.TO_SERVER, HelloPacket.class, HelloPacket::read);
    public static final PacketType<WelcomePacket> WELCOME =
            type("welcome", Direction.TO_CLIENT, WelcomePacket.class, WelcomePacket::read);
    public static final PacketType<FrameSyncPacket> FRAME_SYNC =
            type("frame_sync", Direction.TO_CLIENT, FrameSyncPacket.class, FrameSyncPacket::read);
    public static final PacketType<FrameAddPacket> FRAME_ADD =
            type("frame_add", Direction.TO_CLIENT, FrameAddPacket.class, FrameAddPacket::read);
    public static final PacketType<FrameUpdatePacket> FRAME_UPDATE =
            type("frame_update", Direction.TO_CLIENT, FrameUpdatePacket.class, FrameUpdatePacket::read);
    public static final PacketType<FrameRemovePacket> FRAME_REMOVE =
            type("frame_remove", Direction.TO_CLIENT, FrameRemovePacket.class, FrameRemovePacket::read);
    public static final PacketType<MediaRequestPacket> MEDIA_REQUEST =
            type("media_request", Direction.TO_SERVER, MediaRequestPacket.class, MediaRequestPacket::read);
    public static final PacketType<MediaChunkPacket> MEDIA_CHUNK =
            type("media_chunk", Direction.TO_CLIENT, MediaChunkPacket.class, MediaChunkPacket::read);
    public static final PacketType<UploadBeginPacket> UPLOAD_BEGIN =
            type("upload_begin", Direction.TO_SERVER, UploadBeginPacket.class, UploadBeginPacket::read);
    public static final PacketType<UploadChunkPacket> UPLOAD_CHUNK =
            type("upload_chunk", Direction.TO_SERVER, UploadChunkPacket.class, UploadChunkPacket::read);
    public static final PacketType<UploadEndPacket> UPLOAD_END =
            type("upload_end", Direction.TO_SERVER, UploadEndPacket.class, UploadEndPacket::read);
    public static final PacketType<UploadResultPacket> UPLOAD_RESULT =
            type("upload_result", Direction.TO_CLIENT, UploadResultPacket.class, UploadResultPacket::read);
    public static final PacketType<FrameEditPacket> FRAME_EDIT =
            type("frame_edit", Direction.TO_SERVER, FrameEditPacket.class, FrameEditPacket::read);
    public static final PacketType<EditResultPacket> EDIT_RESULT =
            type("edit_result", Direction.TO_CLIENT, EditResultPacket.class, EditResultPacket::read);
    public static final PacketType<LibraryRequestPacket> LIBRARY_REQUEST =
            type("library_request", Direction.TO_SERVER, LibraryRequestPacket.class, LibraryRequestPacket::read);
    public static final PacketType<LibraryListPacket> LIBRARY_LIST =
            type("library_list", Direction.TO_CLIENT, LibraryListPacket.class, LibraryListPacket::read);

    public static final List<PacketType<?>> ALL = List.of(HELLO, WELCOME, FRAME_SYNC, FRAME_ADD, FRAME_UPDATE,
            FRAME_REMOVE, MEDIA_REQUEST, MEDIA_CHUNK, UPLOAD_BEGIN, UPLOAD_CHUNK, UPLOAD_END, UPLOAD_RESULT,
            FRAME_EDIT, EDIT_RESULT, LIBRARY_REQUEST, LIBRARY_LIST);

    private static final Map<String, PacketType<?>> BY_CHANNEL =
            ALL.stream().collect(Collectors.toUnmodifiableMap(PacketType::channel, Function.identity()));

    private Packets() {
    }

    private static <T extends Packet> PacketType<T> type(String name, Direction direction, Class<T> packetClass,
                                                         Function<PacketReader, T> reader) {
        return new PacketType<>(name, direction, packetClass, reader);
    }

    public static PacketType<?> byChannel(String channel) {
        PacketType<?> type = BY_CHANNEL.get(channel);
        if (type == null) {
            throw new ProtocolException("Unknown channel " + channel);
        }
        return type;
    }

    public static List<PacketType<?>> of(Direction direction) {
        return ALL.stream().filter(type -> type.direction() == direction).toList();
    }

    /** Header + body. Throws if the result exceeds the vanilla limit for its direction. */
    public static byte[] encode(Packet packet) {
        PacketWriter out = new PacketWriter(64);
        out.writeVarInt(XCFrameConstants.PROTOCOL_VERSION);
        packet.write(out);
        byte[] bytes = out.toByteArray();
        if (bytes.length > packet.type().maxPayload()) {
            throw new ProtocolException(packet.type().name() + " too large: " + bytes.length + " bytes");
        }
        return bytes;
    }

    /**
     * Decodes a payload of the given type. A different protocol version raises {@link ProtocolMismatchException}
     * before the body is touched, and trailing bytes are rejected.
     */
    public static <T extends Packet> T decode(PacketType<T> type, byte[] payload) {
        if (payload.length > type.maxPayload()) {
            throw new ProtocolException(type.name() + " too large: " + payload.length + " bytes");
        }
        PacketReader in = new PacketReader(payload);
        int version = in.readVarInt();
        if (version != XCFrameConstants.PROTOCOL_VERSION) {
            throw new ProtocolMismatchException(version, XCFrameConstants.PROTOCOL_VERSION);
        }
        T packet = type.reader().apply(in);
        if (in.remaining() != 0) {
            throw new ProtocolException(type.name() + " has " + in.remaining() + " trailing bytes");
        }
        return packet;
    }

    /** Reads only the protocol version header (used by the server to answer outdated clients). */
    public static int peekVersion(byte[] payload) {
        return new PacketReader(payload).readVarInt();
    }
}
