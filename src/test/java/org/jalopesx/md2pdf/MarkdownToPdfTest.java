package org.jalopesx.md2pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class MarkdownToPdfTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void convertsFolderKeepingStructureAndSkippingExcluded() throws Exception {
        Path docs = temp.newFolder("docs").toPath();
        Files.createDirectories(docs.resolve("manual"));
        Files.createDirectories(docs.resolve("drafts"));
        Files.writeString(docs.resolve("manual/guide-pt-PT.md"), "# Guia\n\n| a | b |\n|---|---|\n| 1 | 2 |\n", StandardCharsets.UTF_8);
        Files.writeString(docs.resolve("drafts/skip.md"), "# Skip\n", StandardCharsets.UTF_8);
        Path out = temp.getRoot().toPath().resolve("out");

        int count = new MarkdownToPdf(ConverterOptions.parse(new String[] { docs.toString(), out.toString(), "--exclude", "drafts", "--footer-disclaimer", "Confidential" })).run();

        assertEquals(1, count);
        Path pdf = out.resolve("manual/guide-pt-PT.pdf");
        assertTrue(Files.isRegularFile(pdf));
        assertTrue(new String(Files.readAllBytes(pdf), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
        assertFalse(Files.exists(out.resolve("drafts")));
    }

    @Test
    public void cleanOnlyWhenAsked() throws Exception {
        Path docs = temp.newFolder("in").toPath();
        Files.writeString(docs.resolve("a.md"), "# A\n", StandardCharsets.UTF_8);
        Path out = temp.newFolder("result").toPath();
        Files.writeString(out.resolve("keep.txt"), "x");

        new MarkdownToPdf(ConverterOptions.parse(new String[] { docs.toString(), out.toString() })).run();
        assertTrue(Files.exists(out.resolve("keep.txt")));

        new MarkdownToPdf(ConverterOptions.parse(new String[] { docs.toString(), out.toString(), "--clean" })).run();
        assertFalse(Files.exists(out.resolve("keep.txt")));
        assertTrue(Files.exists(out.resolve("a.pdf")));
    }

    @Test
    public void defaultsUseBuiltInBrainPlayLogosAndDisclaimer() {
        ConverterOptions options = ConverterOptions.parse(new String[] { "in", "out" });
        assertTrue(Files.isRegularFile(options.coverLogo()));
        assertTrue(Files.isRegularFile(options.headerLogo()));
        assertTrue(Files.isRegularFile(options.footerLogo()));
        assertEquals(ConverterOptions.DEFAULT_DISCLAIMER, options.footerDisclaimer());
        String html = new MarkdownToPdf(options).buildHtml("# Title\n\nBody", "doc-pt-PT.md", LocalDate.of(2026, 12, 14));
        assertTrue(html.contains("<html lang=\"pt-PT\">"));
        assertTrue(html.contains("class=\"cover-title\">Title</h1>"));
        assertTrue(html.contains("14 de dezembro de 2026"));
        assertTrue(html.contains("class=\"page-header\""));
        assertTrue(html.contains("BrainPlay Solutions"));
    }

    @Test
    public void headingsRequireTheirMinimumRemainingPageHeight() {
        String html = new MarkdownToPdf(ConverterOptions.parse(new String[] { "in", "out" })).buildHtml("# First\n\n## Second\n\n### Third", "doc.md",
                LocalDate.of(2026, 12, 14));

        // Body lines are 10pt * 1.45 = 14.5pt high.
        assertTrue(html.contains("-fs-page-break-min-height: 174pt;")); // h1: 12 lines
        assertTrue(html.contains("-fs-page-break-min-height: 116pt;")); // h2: 8 lines
        assertTrue(html.contains("-fs-page-break-min-height: 58pt;")); // h3: 4 lines
    }

    @Test
    public void movesHeadingsWhenTheirRequiredLinesDoNotRemain() throws Exception {
        assertHeadingMoved("heading-1", "#", 620);
        assertHeadingMoved("heading-2", "##", 600);
        assertHeadingMoved("heading-3", "###", 640);
    }

    private void assertHeadingMoved(String name, String markdownHeading, int fillerHeight) throws Exception {
        Path source = temp.newFile(name + ".md").toPath();
        Files.writeString(source, "<div style=\"height: " + fillerHeight + "pt\">Filler marker</div>\n\n" + markdownHeading
                + " Heading marker\n\nHeading body", StandardCharsets.UTF_8);
        Path out = temp.newFolder(name + "-out").toPath();

        new MarkdownToPdf(ConverterOptions.parse(new String[] { source.toString(), out.toString(), "--cover-logo", "none", "--header-logo", "none", "--footer-logo",
                "none", "--footer-disclaimer", "none" })).run();

        try (PDDocument pdf = PDDocument.load(out.resolve(name + ".pdf").toFile())) {
            assertEquals(3, pdf.getNumberOfPages());
            assertFalse(pageText(pdf, 2).contains("Heading marker"));
            assertTrue(pageText(pdf, 3).contains("Heading marker"));
        }
    }

    @Test
    public void logosAndDisclaimerCanBeReplacedOrRemoved() throws Exception {
        Path logo = temp.newFile("club.png").toPath();
        ConverterOptions options = ConverterOptions.parse(new String[] { "in", "out", "--cover-logo", logo.toString(), "--header-logo", "none", "--footer-logo", "none",
                "--footer-disclaimer", "Rights <reserved>" });
        assertEquals(logo, options.coverLogo());
        String html = new MarkdownToPdf(options).buildHtml("# Title", "doc.md", LocalDate.of(2026, 12, 14));
        assertFalse(html.contains("class=\"page-header\""));
        assertTrue(html.contains("Rights &lt;reserved&gt;"));
        assertFalse(html.contains("BrainPlay"));

        assertEquals(null, ConverterOptions.parse(new String[] { "in", "out", "--footer-disclaimer", "none" }).footerDisclaimer());
    }

    @Test
    public void refusesToCleanInputReachedThroughALink() throws Exception {
        Path root = temp.newFolder("root").toPath();
        Path docs = Files.createDirectories(root.resolve("docs"));
        Files.writeString(docs.resolve("a.md"), "# A\n", StandardCharsets.UTF_8);
        Path alias = Files.createSymbolicLink(temp.getRoot().toPath().resolve("alias"), root);
        try {
            new MarkdownToPdf(ConverterOptions.parse(new String[] { docs.toString(), alias.resolve("docs").toString(), "--clean" })).run();
            fail("Expected the clean to be refused");
        } catch (IllegalArgumentException expected) {
            assertTrue(Files.exists(docs.resolve("a.md")));
        }
    }

    @Test
    public void outputEqualToInputWritesNextToSources() throws Exception {
        Path docs = temp.newFolder("same").toPath();
        Files.writeString(docs.resolve("a.md"), "# A\n", StandardCharsets.UTF_8);
        assertEquals(1, new MarkdownToPdf(ConverterOptions.parse(new String[] { docs.toString(), docs.toString() })).run());
        assertTrue(Files.exists(docs.resolve("a.pdf")));
    }

    @Test
    public void cleanAlsoAppliesToSingleFile() throws Exception {
        Path source = temp.newFile("one.md").toPath();
        Files.writeString(source, "# One\n", StandardCharsets.UTF_8);
        Path out = temp.newFolder("single-out").toPath();
        Files.writeString(out.resolve("stale.pdf"), "x");
        new MarkdownToPdf(ConverterOptions.parse(new String[] { source.toString(), out.toString(), "--clean" })).run();
        assertFalse(Files.exists(out.resolve("stale.pdf")));
        assertTrue(Files.exists(out.resolve("one.pdf")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingLogoFile() {
        ConverterOptions.parse(new String[] { "in", "out", "--cover-logo", "does-not-exist.png" });
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownOption() {
        ConverterOptions.parse(new String[] { "in", "out", "--bogus" });
    }

    private static String pageText(PDDocument pdf, int page) throws Exception {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(pdf);
    }
}
