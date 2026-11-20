package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.MediaType;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;
import java.util.ArrayList;
import java.util.List;

/** Server to client: library entries for the editor's image picker. */
public record LibraryListPacket(List<Entry> entries) implements Packet {

    public static final int MAX_ENTRIES = 200;

    public record Entry(String hash, String name, MediaType type, int width, int height) {
    }

    public static LibraryListPacket read(PacketReader in) {
        int count = in.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new ProtocolException("Too many entries: " + count);
        }
        List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new Entry(Hashes.readHash(in), in.readString(64), MediaType.byId(in.readByte()),
                    in.readVarInt(), in.readVarInt()));
        }
        return new LibraryListPacket(entries);
    }

    @Override
    public void write(PacketWriter out) {
        out.writeVarInt(entries.size());
        for (Entry entry : entries) {
            out.writeString(entry.hash()).writeString(entry.name()).writeByte(entry.type().ordinal())
                    .writeVarInt(entry.width()).writeVarInt(entry.height());
        }
    }

    @Override
    public PacketType<?> type() {
        return Packets.LIBRARY_LIST;
    }
}
