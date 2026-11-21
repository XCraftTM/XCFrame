package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.model.MediaType;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;

/** Wire format of {@link FrameData}, shared by the frame packets. */
public final class FrameCodec {

    /** Hard upper bound for frame sizes on the wire; real limits come from the server config. */
    public static final float MAX_BLOCKS = 256;

    private FrameCodec() {
    }

    public static void write(PacketWriter out, FrameData frame) {
        out.writeUuid(frame.id())
                .writeString(frame.world())
                .writeInt(frame.x()).writeInt(frame.y()).writeInt(frame.z())
                .writeByte(frame.facing().ordinal())
                .writeByte(frame.rotation())
                .writeFloat(frame.width()).writeFloat(frame.height())
                .writeFloat(frame.offsetU()).writeFloat(frame.offsetV())
                .writeString(frame.mediaHash())
                .writeString(frame.mediaName())
                .writeByte(frame.mediaType().ordinal())
                .writeVarInt(frame.mediaWidth()).writeVarInt(frame.mediaHeight())
                .writeLong(frame.animStart())
                .writeByte(frame.fitMode().ordinal())
                .writeBoolean(frame.fullBright())
                .writeByte(frame.filter().ordinal())
                .writeBoolean(frame.editable());
    }

    public static FrameData read(PacketReader in) {
        FrameData frame = new FrameData(
                in.readUuid(),
                in.readString(256),
                in.readInt(), in.readInt(), in.readInt(),
                Facing.byId(in.readByte()),
                in.readByte() & 3,
                in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(),
                Hashes.readHash(in),
                in.readString(64),
                MediaType.byId(in.readByte()),
                in.readVarInt(), in.readVarInt(),
                in.readLong(),
                FitMode.byId(in.readByte()),
                in.readBoolean(),
                TextureFilter.byId(in.readByte()),
                in.readBoolean());
        checkSize(frame.width());
        checkSize(frame.height());
        checkOffset(frame.offsetU());
        checkOffset(frame.offsetV());
        return frame;
    }

    public static void checkSize(float blocks) {
        if (!(blocks > 0 && blocks <= MAX_BLOCKS)) {
            throw new ProtocolException("Bad frame size " + blocks);
        }
    }

    public static void checkOffset(float blocks) {
        if (!(Math.abs(blocks) <= MAX_BLOCKS)) {
            throw new ProtocolException("Bad frame offset " + blocks);
        }
    }
}
