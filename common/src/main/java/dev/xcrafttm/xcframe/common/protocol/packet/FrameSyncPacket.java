package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;
import java.util.ArrayList;
import java.util.List;

/** Server to client: replaces the client's whole frame list for {@code world}. */
public record FrameSyncPacket(String world, List<FrameData> frames) implements Packet {

    public static final int MAX_FRAMES = 4096;

    public static FrameSyncPacket read(PacketReader in) {
        String world = in.readString(256);
        int count = in.readVarInt();
        if (count < 0 || count > MAX_FRAMES) {
            throw new ProtocolException("Too many frames: " + count);
        }
        List<FrameData> frames = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            frames.add(FrameCodec.read(in));
        }
        return new FrameSyncPacket(world, frames);
    }

    @Override
    public void write(PacketWriter out) {
        out.writeString(world).writeVarInt(frames.size());
        frames.forEach(frame -> FrameCodec.write(out, frame));
    }

    @Override
    public PacketType<?> type() {
        return Packets.FRAME_SYNC;
    }
}
