package dev.xcrafttm.xcframe.common.protocol;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Counterpart of {@link PacketWriter}. Every length is checked against the remaining bytes and a cap. */
public final class PacketReader {

    private final byte[] data;
    private int pos;

    public PacketReader(byte[] data) {
        this.data = data;
    }

    public int remaining() {
        return data.length - pos;
    }

    public int readByte() {
        if (pos >= data.length) {
            throw new ProtocolException("Unexpected end of packet");
        }
        return data[pos++] & 0xFF;
    }

    public boolean readBoolean() {
        return readByte() != 0;
    }

    public int readVarInt() {
        int value = 0;
        int shift = 0;
        while (true) {
            int b = readByte();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return value;
            }
            shift += 7;
            if (shift >= 35) {
                throw new ProtocolException("VarInt too long");
            }
        }
    }

    public int readInt() {
        return (readByte() << 24) | (readByte() << 16) | (readByte() << 8) | readByte();
    }

    public long readLong() {
        return ((long) readInt() << 32) | (readInt() & 0xFFFFFFFFL);
    }

    public float readFloat() {
        return Float.intBitsToFloat(readInt());
    }

    public String readString(int maxBytes) {
        int length = readLength(maxBytes);
        String value = new String(data, pos, length, StandardCharsets.UTF_8);
        pos += length;
        return value;
    }

    public byte[] readBytes(int maxBytes) {
        int length = readLength(maxBytes);
        byte[] value = new byte[length];
        System.arraycopy(data, pos, value, 0, length);
        pos += length;
        return value;
    }

    public UUID readUuid() {
        return new UUID(readLong(), readLong());
    }

    private int readLength(int max) {
        int length = readVarInt();
        if (length < 0 || length > max || length > remaining()) {
            throw new ProtocolException("Bad length " + length + " (max " + max + ", remaining " + remaining() + ")");
        }
        return length;
    }
}
