package org.jalopesx.md2pdf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Command-line options. Everything except input and output is optional. */
public record ConverterOptions(Path input, Path output, Path headerLogo, Path coverLogo, Path footerLogo, String footerText, Path stylesheet, Set<String> excludedDirectories,
        boolean clean, boolean cover) {

    static final String USAGE = """
            Usage: java -jar markdown-2-pdf.jar <input> <output> [options]

              <input>   A Markdown file, or a folder whose .md files are converted (subfolders included)
              <output>  Folder where the PDFs are written, keeping the input's folder structure

            Options:
              --header-logo <image>   Logo at the top right of every page after the cover
              --cover-logo <image>    Logo on the cover (default: the header logo)
              --footer-logo <image>   Logo at the bottom left of every page after the cover
              --footer-text <text>    Text in the footer, such as a confidentiality notice
              --css <file>            Extra stylesheet, applied after the built-in one
              --exclude <folder>      Folder name to skip; repeat for more
              --no-cover              Do not add a cover page
              --clean                 Delete the output folder before writing
              -h, --help              Show this help
            """;

    /** Parses the arguments; returns null when help was asked for. */
    static ConverterOptions parse(String[] args) {
        Path input = null;
        Path output = null;
        Path headerLogo = null;
        Path coverLogo = null;
        Path footerLogo = null;
        String footerText = null;
        Path stylesheet = null;
        Set<String> excluded = new LinkedHashSet<>();
        boolean clean = false;
        boolean cover = true;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "-h", "--help" -> {
                    return null;
                }
                case "--header-logo" -> headerLogo = existingFile(value(args, ++i, arg));
                case "--cover-logo" -> coverLogo = existingFile(value(args, ++i, arg));
                case "--footer-logo" -> footerLogo = existingFile(value(args, ++i, arg));
                case "--footer-text" -> footerText = value(args, ++i, arg);
                case "--css" -> stylesheet = existingFile(value(args, ++i, arg));
                case "--exclude" -> excluded.add(value(args, ++i, arg).toLowerCase(Locale.ROOT));
                case "--clean" -> clean = true;
                case "--no-cover" -> cover = false;
                default -> {
                    if (arg.startsWith("-")) {
                        throw new IllegalArgumentException("Unknown option: " + arg);
                    }
                    if (input == null) {
                        input = Path.of(arg).toAbsolutePath().normalize();
                    } else if (output == null) {
                        output = Path.of(arg).toAbsolutePath().normalize();
                    } else {
                        throw new IllegalArgumentException("Unexpected argument: " + arg);
                    }
                }
            }
        }
        if (input == null || output == null) {
            throw new IllegalArgumentException("Both <input> and <output> are required.");
        }
        return new ConverterOptions(input, output, headerLogo, coverLogo != null ? coverLogo : headerLogo, footerLogo, footerText, stylesheet, Set.copyOf(excluded), clean,
                cover);
    }

    private static String value(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }

    private static Path existingFile(String value) {
        Path path = Path.of(value).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("File does not exist: " + path);
        }
        return path;
    }
}
