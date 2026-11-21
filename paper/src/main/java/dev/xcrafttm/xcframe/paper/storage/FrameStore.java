package dev.xcrafttm.xcframe.paper.storage;

import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Frames table access. */
public final class FrameStore {

    private final Database db;

    public FrameStore(Database db) {
        this.db = db;
    }

    public List<Frame> loadAll() throws SQLException {
        List<Frame> result = new ArrayList<>();
        try (PreparedStatement st = db.connection().prepareStatement("SELECT * FROM frames");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                result.add(new Frame(
                        UUID.fromString(rs.getString("id")),
                        rs.getString("world"),
                        rs.getInt("x"),
                        rs.getInt("y"),
                        rs.getInt("z"),
                        Facing.byId(rs.getInt("facing")),
                        rs.getInt("rotation") & 3,
                        rs.getFloat("width"),
                        rs.getFloat("height"),
                        rs.getFloat("offset_u"),
                        rs.getFloat("offset_v"),
                        rs.getString("media_hash"),
                        FitMode.valueOf(rs.getString("fit")),
                        rs.getInt("full_bright") != 0,
                        filter(rs.getString("filter")),
                        rs.getLong("anim_start"),
                        UUID.fromString(rs.getString("owner")),
                        rs.getString("owner_name"),
                        rs.getLong("created")));
            }
        }
        return result;
    }

    private static TextureFilter filter(String name) {
        try {
            return name == null ? TextureFilter.AUTO : TextureFilter.parse(name);
        } catch (IllegalArgumentException e) {
            return TextureFilter.AUTO;
        }
    }

    public void save(Frame f) {
        db.write(c -> {
            try (PreparedStatement st = c.prepareStatement("""
                    INSERT OR REPLACE INTO frames (id, world, x, y, z, facing, rotation, width, height, offset_u,
                      offset_v, media_hash, fit, full_bright, anim_start, owner, owner_name, created, filter)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""")) {
                st.setString(1, f.id().toString());
                st.setString(2, f.world());
                st.setInt(3, f.x());
                st.setInt(4, f.y());
                st.setInt(5, f.z());
                st.setInt(6, f.facing().ordinal());
                st.setInt(7, f.rotation());
                st.setFloat(8, f.width());
                st.setFloat(9, f.height());
                st.setFloat(10, f.offsetU());
                st.setFloat(11, f.offsetV());
                st.setString(12, f.mediaHash());
                st.setString(13, f.fit().name());
                st.setInt(14, f.fullBright() ? 1 : 0);
                st.setLong(15, f.animStart());
                st.setString(16, f.owner().toString());
                st.setString(17, f.ownerName());
                st.setLong(18, f.created());
                st.setString(19, f.filter().name());
                st.executeUpdate();
            }
        });
    }

    public void delete(UUID id) {
        db.write(c -> {
            try (PreparedStatement st = c.prepareStatement("DELETE FROM frames WHERE id = ?")) {
                st.setString(1, id.toString());
                st.executeUpdate();
            }
        });
    }
}
