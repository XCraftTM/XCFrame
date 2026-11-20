package dev.xcrafttm.xcframe.paper.storage;

import dev.xcrafttm.xcframe.common.model.MediaType;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Media table access. */
public final class MediaStore {

    private final Database db;

    public MediaStore(Database db) {
        this.db = db;
    }

    public List<MediaInfo> loadAll() throws SQLException {
        List<MediaInfo> result = new ArrayList<>();
        try (PreparedStatement st = db.connection().prepareStatement("SELECT * FROM media");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                String uploader = rs.getString("uploader");
                result.add(new MediaInfo(
                        rs.getString("hash"),
                        MediaType.valueOf(rs.getString("type")),
                        rs.getInt("width"),
                        rs.getInt("height"),
                        rs.getInt("frame_count"),
                        rs.getLong("duration_ms"),
                        rs.getLong("size_bytes"),
                        rs.getString("name"),
                        uploader == null ? null : UUID.fromString(uploader),
                        rs.getString("uploader_name"),
                        rs.getString("source"),
                        rs.getLong("created")));
            }
        }
        return result;
    }

    public void save(MediaInfo m) {
        db.write(c -> {
            try (PreparedStatement st = c.prepareStatement("""
                    INSERT OR REPLACE INTO media (hash, type, width, height, frame_count, duration_ms, size_bytes,
                      name, uploader, uploader_name, source, created) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""")) {
                st.setString(1, m.hash());
                st.setString(2, m.type().name());
                st.setInt(3, m.width());
                st.setInt(4, m.height());
                st.setInt(5, m.frameCount());
                st.setLong(6, m.durationMs());
                st.setLong(7, m.sizeBytes());
                st.setString(8, m.name());
                st.setString(9, m.uploader() == null ? null : m.uploader().toString());
                st.setString(10, m.uploaderName());
                st.setString(11, m.source());
                st.setLong(12, m.created());
                st.executeUpdate();
            }
        });
    }

    public void delete(String hash) {
        db.write(c -> {
            try (PreparedStatement st = c.prepareStatement("DELETE FROM media WHERE hash = ?")) {
                st.setString(1, hash);
                st.executeUpdate();
            }
        });
    }
}
