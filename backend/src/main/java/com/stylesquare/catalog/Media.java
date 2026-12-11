package com.stylesquare.catalog;

import com.stylesquare.common.Rows;
import java.io.*;
import java.time.Duration;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static com.stylesquare.common.ApiErrors.invalid;

@RestController
public class Media {
    private final Rows rows;
    public Media(Rows rows) { this.rows=rows; }

    @PostMapping("/api/admin/media")
    Map<String,String> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize()>2_000_000) throw invalid("Select an image up to 2 MB.");
        byte[] content=file.getBytes();
        String mime;
        try (var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            var readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalid("Only PNG and JPEG are supported.");
            var reader=readers.next();
            try {
                reader.setInput(stream);
                mime=switch(reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "png" -> "image/png";
                    case "jpeg","jpg" -> "image/jpeg";
                    default -> throw invalid("Only PNG and JPEG are supported.");
                };
                if (reader.getWidth(0)>6000 || reader.getHeight(0)>6000) throw invalid("Image dimensions exceed 6000 pixels.");
            } finally {
                reader.dispose();
            }
        } catch (IOException malformed) {
            throw invalid("Unreadable image.");
        }
        String id=UUID.randomUUID().toString();
        rows.update("INSERT INTO media(id,mime,content) VALUES(?,?,?)",id,mime,content);
        return Map.of("url","/api/catalog/media/" + id);
    }

    @GetMapping("/api/catalog/media/{id}")
    ResponseEntity<byte[]> show(@PathVariable String id) {
        var row=rows.one("SELECT mime,content FROM media WHERE id=?",id);
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .contentType(MediaType.parseMediaType((String)row.get("mime"))).body((byte[])row.get("content"));
    }
}

