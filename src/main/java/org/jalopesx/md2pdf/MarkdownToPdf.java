package org.jalopesx.md2pdf;

import com.vladsch.flexmark.ext.autolink.AutolinkExtension;
import com.vladsch.flexmark.ext.gfm.strikethrough.StrikethroughExtension;
import com.vladsch.flexmark.ext.gfm.tasklist.TaskListExtension;
import com.vladsch.flexmark.ext.tables.TablesExtension;
import com.vladsch.flexmark.html.HtmlRenderer;
import com.vladsch.flexmark.parser.Parser;
import com.vladsch.flexmark.pdf.converter.PdfConverterExtension;
import com.vladsch.flexmark.util.data.MutableDataSet;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Converts every Markdown document under a folder (or a single Markdown file) to PDF, with a cover page and optional running header and footer. */
public final class MarkdownToPdf {

    /** Recognized language suffixes; longer suffixes first. Other names are English. */
    private static final Map<String, Locale> LANGUAGE_SUFFIXES = linkedMap("-pt-PT.md", Locale.forLanguageTag("pt-PT"), "-en-GB.md", Locale.forLanguageTag("en-GB"), "-es-ES.md",
            Locale.forLanguageTag("es-ES"), "-pt.md", Locale.forLanguageTag("pt-PT"), "-eng.md", Locale.forLanguageTag("en-GB"));

    private static final MutableDataSet OPTIONS = new MutableDataSet().set(Parser.EXTENSIONS,
            List.of(AutolinkExtension.create(), StrikethroughExtension.create(), TaskListExtension.create(), TablesExtension.create()));

    private static final Parser PARSER = Parser.builder(OPTIONS).build();
    private static final HtmlRenderer HTML_RENDERER = HtmlRenderer.builder(OPTIONS).build();
    private static final String DEFAULT_STYLESHEET = readResource("default.css");

    private final ConverterOptions options;

    public MarkdownToPdf(ConverterOptions options) {
        this.options = options;
    }

    public static void main(String[] args) {
        ConverterOptions options;
        try {
            options = ConverterOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println();
            System.err.println(ConverterOptions.USAGE);
            System.exit(2);
            return;
        }
        if (options == null) {
            System.out.println(ConverterOptions.USAGE);
            return;
        }
        try {
            int count = new MarkdownToPdf(options).run();
            System.out.println("Generated " + count + " PDF file(s) in " + options.output());
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Converts the input and returns how many PDFs were written. */
    public int run() throws IOException {
        Path input = options.input();
        Path output = options.output();
        boolean singleFile = Files.isRegularFile(input);
        if (!singleFile && !Files.isDirectory(input)) {
            throw new IllegalArgumentException("Input does not exist: " + input);
        }
        Path realInput = input.toRealPath();
        Path realOutput = realPath(output);
        if (options.clean()) {
            if (realInput.startsWith(realOutput)) {
                throw new IllegalArgumentException("Refusing to clean an output folder that contains the input: " + output);
            }
            cleanDirectory(output);
        }
        Files.createDirectories(output);
        if (singleFile) {
            convert(input, output.resolve(pdfName(input.getFileName().toString())));
            return 1;
        }
        // PDFs written inside the input folder are not inputs, but an output equal to the input keeps every source.
        boolean outputInsideInput = realOutput.startsWith(realInput) && !realOutput.equals(realInput);
        int count = 0;
        List<Path> sources;
        try (Stream<Path> files = Files.walk(input)) {
            sources = files.filter(Files::isRegularFile).filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".md"))
                    .filter(file -> !outputInsideInput || !file.startsWith(output)).filter(file -> !isExcluded(input.relativize(file))).sorted().toList();
        }
        for (Path source : sources) {
            Path relative = input.relativize(source);
            Path target = output.resolve(relative.resolveSibling(pdfName(relative.getFileName().toString())));
            Files.createDirectories(target.getParent());
            convert(source, target);
            count++;
        }
        return count;
    }

    /** The path with links resolved, for the longest part that exists; the rest is appended as written. */
    private static Path realPath(Path path) throws IOException {
        Path existing = path;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return path;
        }
        return existing.toRealPath().resolve(existing.relativize(path)).normalize();
    }

    private void convert(Path source, Path target) throws IOException {
        String fileName = source.getFileName().toString();
        String html = buildHtml(Files.readString(source, StandardCharsets.UTF_8), fileName, LocalDate.now());
        PdfConverterExtension.exportToPdf(target.toString(), html, source.toAbsolutePath().getParent().toUri().toString(), OPTIONS);
        System.out.println("Generated: " + target);
    }

    /** The HTML exported to PDF: cover (logo, title, localized date), running header and footer, and the document. Each logo and the disclaimer may be absent. */
    String buildHtml(String source, String sourceFileName, LocalDate generatedOn) {
        String markdown = source.replaceAll("[\\u2010-\\u2015]", "-");
        String content = HTML_RENDERER.render(PARSER.parse(markdown));
        StringBuilder html = new StringBuilder("<!DOCTYPE html><html lang=\"").append(documentLocale(sourceFileName).toLanguageTag())
                .append("\"><head><meta charset=\"UTF-8\"/><style>").append(DEFAULT_STYLESHEET).append("</style>");
        html.append("</head><body>").append(runningHeader()).append(runningFooter());
        html.append(cover(extractTitle(markdown, sourceFileName), formatDate(sourceFileName, generatedOn)));
        return html.append("<main class=\"document-content\">").append(content).append("</main></body></html>").toString();
    }

    private String runningHeader() {
        if (options.headerLogo() == null) {
            return "";
        }
        return "<div class=\"page-header\"><img src=\"" + uri(options.headerLogo()) + "\" alt=\"\"/></div>";
    }

    private String runningFooter() {
        if (options.footerLogo() == null && options.footerDisclaimer() == null) {
            return "";
        }
        StringBuilder footer = new StringBuilder("<div class=\"page-footer\"><div class=\"page-footer-brand\">");
        if (options.footerLogo() != null) {
            footer.append("<img src=\"").append(uri(options.footerLogo())).append("\" alt=\"\"/>");
        }
        footer.append("</div><div class=\"page-footer-disclaimer\">");
        if (options.footerDisclaimer() != null) {
            footer.append(escapeHtml(options.footerDisclaimer()));
        }
        return footer.append("</div></div>").toString();
    }

    private String cover(String title, String date) {
        StringBuilder cover = new StringBuilder("<section class=\"cover\">");
        Path logo = options.coverLogo();
        if (logo != null) {
            cover.append("<div class=\"cover-logo-frame\"><img class=\"cover-logo\" src=\"").append(uri(logo)).append("\" alt=\"\"/></div>");
        }
        return cover.append("<h1 class=\"cover-title\">").append(escapeHtml(title)).append("</h1><p class=\"cover-date\">").append(escapeHtml(date))
                .append("</p></section>").toString();
    }

    private boolean isExcluded(Path relative) {
        for (Path part : relative) {
            if (options.excludedDirectories().contains(part.toString().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** Language of a document from its file-name suffix, such as {@code -pt-PT.md}; other names are English. */
    static Locale documentLocale(String fileName) {
        for (Map.Entry<String, Locale> suffix : LANGUAGE_SUFFIXES.entrySet()) {
            if (fileName.endsWith(suffix.getKey())) {
                return suffix.getValue();
            }
        }
        return Locale.forLanguageTag("en-GB");
    }

    static String formatDate(String sourceFileName, LocalDate date) {
        Locale locale = documentLocale(sourceFileName);
        String pattern = "en".equals(locale.getLanguage()) ? "d MMMM uuuu" : "d 'de' MMMM 'de' uuuu";
        return date.format(DateTimeFormatter.ofPattern(pattern, locale));
    }

    static String extractTitle(String markdown, String fileName) {
        return markdown.lines().filter(line -> line.startsWith("# ")).map(line -> line.substring(2).replaceAll("[`*_~]", "").trim()).filter(title -> !title.isEmpty()).findFirst()
                .orElse(fileName.substring(0, fileName.length() - 3));
    }

    private static String pdfName(String markdownName) {
        return markdownName.substring(0, markdownName.length() - 3) + ".pdf";
    }

    /** Empties the folder, refusing to follow links. */
    private static void cleanDirectory(Path directory) throws IOException {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) throws IOException {
                rejectLink(dir, attributes);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                rejectLink(file, attributes);
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                if (error != null) {
                    throw error;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void rejectLink(Path path, BasicFileAttributes attributes) throws IOException {
        if (attributes.isSymbolicLink() || attributes.isOther()) {
            throw new IOException("Refusing to delete a linked or special path: " + path);
        }
    }

    private static String uri(Path path) {
        return escapeHtml(path.toUri().toString());
    }

    private static String readResource(String name) {
        try (InputStream stream = MarkdownToPdf.class.getResourceAsStream(name)) {
            if (stream == null) {
                throw new IllegalStateException("Missing resource: " + name);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static Map<String, Locale> linkedMap(Object... entries) {
        Map<String, Locale> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], (Locale) entries[index + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
