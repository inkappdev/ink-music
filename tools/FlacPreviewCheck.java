import app.ink.music.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import kotlin.Unit;

// Explicit network smoke test for the packaged Linux preview. No app profile or login.
class FlacPreviewCheck {
    public static void main(String[] args) throws Exception {
        var catalog = DownloadCatalog.valueOf(args.length == 0 ? "LABELS" : args[0]);
        var track = switch (catalog) {
            case COMMUNITY -> new YourExtensions.Track("Lots Of Water", "William F Davidson", "", 195920, "");
            case COMMONS -> new YourExtensions.Track("Orchestral Suite No. 3 in D major, BWV 1068 - Air (Menuhin)", "Bach", "", 275625, "");
            case BLOC -> new YourExtensions.Track("Rejoice in the Session (Instrumental)", "Headsnack", "Write Your Own Rhymes", 184000, "");
            case LABELS -> new YourExtensions.Track("Big Finger Labyrinth", "Gamardah Fungus", "Nuclear Winter", 528810, "");
            default -> throw new IllegalArgumentException();
        };
        var dir = Files.createTempDirectory("ink-flac-preview-");
        var name = FlacDownload.INSTANCE.name(track.getArtist(), track.getTitle());
        var incoming = Files.createDirectory(dir.resolve("Incoming"));
        var target = FlacFolder.Companion.choose(dir.toFile(), incoming.toFile());
        var song = incoming.resolve(name);
        var directory = ProviderDirectory.INSTANCE;
        var provider = directory.getCurrent().getValue().getProviders().stream()
            .filter(p -> p.getCatalog() == catalog).findFirst().orElseThrow();
        var result = new CompletableFuture<String>();
        try {
            provider.set(dir.toFile(), true);
            FlacDownload.INSTANCE.start(name, track.getDurationMs(), dir.toFile(), List.of(),
                message -> {
                    if (!message.startsWith("Downloading")) result.complete(message);
                    return Unit.INSTANCE;
                }, null, directory.sources(dir.toFile(), track), target.getLabel(),
                () -> target.available(name), staged -> target.publish(name, staged));
            var status = result.get(180, TimeUnit.SECONDS);
            if (!status.equals("Saved to Incoming")) throw new AssertionError(status);
            if (new ProcessBuilder("flac", "-st", song.toString()).inheritIO().start().waitFor() != 0)
                throw new AssertionError("Decode failed");
            System.out.println("Verified " + name + " (" + Files.size(song) + " bytes)");
        } finally {
            provider.set(dir.toFile(), null);
            Files.deleteIfExists(song);
            FlacFolder.Companion.choose(dir.toFile(), null);
            Files.deleteIfExists(incoming);
            Files.deleteIfExists(dir);
        }
    }
}
