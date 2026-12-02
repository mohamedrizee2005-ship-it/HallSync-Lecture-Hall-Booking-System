import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Restore the project’s licensed campus JPEGs using the bundled source catalogue. */
public final class RestoreCampusPhotos {
    public static void main(String[] args) throws Exception {
        Path resources = Path.of("application", "src", "main", "resources");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(25))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        var catalogue = JsonParser.parseString(Files.readString(resources.resolve("campus.json"))).getAsJsonObject();
        for (var entry : catalogue.getAsJsonArray("photos")) {
            var photo = entry.getAsJsonObject();
            String filename = photo.get("file").getAsString();
            if (!filename.matches("[a-zA-Z0-9-]+\\.jpg")) throw new IOException("Invalid photo filename.");
            Path target = resources.resolve("images").resolve(filename);
            if (Files.exists(target)) {
                try (var input = Files.newInputStream(target)) { verify(input.readNBytes(2), filename); }
                continue;
            }
            var request = HttpRequest.newBuilder(URI.create(photo.get("download").getAsString()))
                    .timeout(Duration.ofSeconds(45)).header("User-Agent", "HallSync/3.0 licensed campus photo restore").build();
            for (int attempt = 0; attempt < 2; attempt++) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (var input = response.body()) {
                    if (attempt == 0 && response.statusCode() == 429) {
                        long delay = response.headers().firstValueAsLong("Retry-After").orElse(35);
                        if (delay <= 60) { Thread.sleep(Math.max(2, delay) * 1000); continue; }
                    }
                    if (response.statusCode() != 200) throw new IOException("Photo request returned HTTP " + response.statusCode());
                    byte[] data = input.readNBytes(5_000_001);
                    verify(data, filename);
                    Files.createDirectories(target.getParent());
                    Files.write(target, data, java.nio.file.StandardOpenOption.CREATE_NEW);
                    System.out.println("Restored " + filename);
                    Thread.sleep(3000);
                    break;
                }
            }
        }
    }

    private static void verify(byte[] data, String filename) throws IOException {
        if (data.length < 2 || data.length > 5_000_000 || data[0] != (byte) 0xff || data[1] != (byte) 0xd8)
            throw new IOException("Invalid JPEG for " + filename);
    }
}
