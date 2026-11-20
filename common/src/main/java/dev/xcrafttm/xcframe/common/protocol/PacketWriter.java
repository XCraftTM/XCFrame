package dev.xcrafttm.xcframe.common.protocol;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Big-endian writer with VarInts and length-prefixed strings and byte arrays. */
public final class PacketWriter {

    private final ByteArrayOutputStream out;

    public PacketWriter(int initialSize) {
        this.out = new ByteArrayOutputStream(initialSize);
    }

    public PacketWriter writeByte(int value) {
        out.write(value);
        return this;
    }

    public PacketWriter writeBoolean(boolean value) {
        return writeByte(value ? 1 : 0);
    }

    public PacketWriter writeVarInt(int value) {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
        return this;
    }

    public PacketWriter writeInt(int value) {
        out.write(value >>> 24);
        out.write(value >>> 16);
        out.write(value >>> 8);
        out.write(value);
        return this;
    }

    public PacketWriter writeLong(long value) {
        writeInt((int) (value >>> 32));
        return writeInt((int) value);
    }

    public PacketWriter writeFloat(float value) {
        return writeInt(Float.floatToIntBits(value));
    }

    public PacketWriter writeString(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(bytes.length);
        out.writeBytes(bytes);
        return this;
    }

    public PacketWriter writeBytes(byte[] value) {
        writeVarInt(value.length);
        out.writeBytes(value);
        return this;
    }

    public PacketWriter writeUuid(UUID value) {
        writeLong(value.getMostSignificantBits());
        return writeLong(value.getLeastSignificantBits());
    }

    public byte[] toByteArray() {
        return out.toByteArray();
    }
}
