package org.jalopesx.md2pdf;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Command-line options. Only input and output are required: the logos and the footer disclaimer default to BrainPlay Solutions, whose logos are inside the JAR.
 * A logo is an image file, a built-in logo ({@code brainplaysolutions} or {@code brainplaysolutions-image}), or {@code none}.
 */
public record ConverterOptions(Path input, Path output, Path coverLogo, Path headerLogo, Path footerLogo, String footerDisclaimer, Set<String> excludedDirectories,
        boolean clean) {

    static final String BRAINPLAY_LOGO = "brainplaysolutions";
    static final String BRAINPLAY_ICON = "brainplaysolutions-image";
    static final Set<String> BUILT_IN_LOGOS = Set.of(BRAINPLAY_LOGO, BRAINPLAY_ICON);
    static final String NONE = "none";

    static final String DEFAULT_DISCLAIMER = "This document belongs to BrainPlay Solutions and all information included is strictly confidential all rights reserved, no part of this "
            + "publication may be produced, stored in a retrieval system, or transmitted in any form or by any means electronic, mechanical photocopying or otherwise.";

    static final String USAGE = """
            Usage: java -jar markdown-2-pdf.jar <input> <output> [options]

              <input>   A Markdown file, or a folder whose .md files are converted (subfolders included)
              <output>  Folder where the PDFs are written, keeping the input's folder structure

            Options:
              --cover-logo <logo>         Logo on the cover page (default: brainplaysolutions)
              --header-logo <logo>        Logo at the top right of the other pages (default: brainplaysolutions)
              --footer-logo <logo>        Logo at the bottom left of the other pages (default: brainplaysolutions-image)
              --footer-disclaimer <text>  Footer text (default: BrainPlay Solutions confidentiality notice); "none" removes it
              --exclude <folder>          Folder name to skip; repeat for more
              --clean                     Delete the output folder before writing
              -h, --help                  Show this help

            A <logo> is a path to an image file, a logo built into the JAR
            (brainplaysolutions or brainplaysolutions-image), or "none".
            """;

    private static final Map<String, Path> EXTRACTED_LOGOS = new HashMap<>();

    /** Parses the arguments; returns null when help was asked for. */
    static ConverterOptions parse(String[] args) {
        Path input = null;
        Path output = null;
        String coverLogo = BRAINPLAY_LOGO;
        String headerLogo = BRAINPLAY_LOGO;
        String footerLogo = BRAINPLAY_ICON;
        String disclaimer = DEFAULT_DISCLAIMER;
        Set<String> excluded = new LinkedHashSet<>();
        boolean clean = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "-h", "--help" -> {
                    return null;
                }
                case "--cover-logo" -> coverLogo = value(args, ++i, arg);
                case "--header-logo" -> headerLogo = value(args, ++i, arg);
                case "--footer-logo" -> footerLogo = value(args, ++i, arg);
                case "--footer-disclaimer" -> disclaimer = value(args, ++i, arg);
                case "--exclude" -> excluded.add(value(args, ++i, arg).toLowerCase(Locale.ROOT));
                case "--clean" -> clean = true;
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
        String footerDisclaimer = NONE.equalsIgnoreCase(disclaimer) || disclaimer.isBlank() ? null : disclaimer;
        return new ConverterOptions(input, output, logo(coverLogo), logo(headerLogo), logo(footerLogo), footerDisclaimer, Set.copyOf(excluded), clean);
    }

    /** Resolves a logo argument to an image file, or null for none. Built-in logos are copied out of the JAR once. */
    static Path logo(String value) {
        String name = value.toLowerCase(Locale.ROOT);
        if (NONE.equals(name)) {
            return null;
        }
        if (BUILT_IN_LOGOS.contains(name)) {
            return builtInLogo(name);
        }
        Path path = Path.of(value).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Logo file does not exist: " + path + " (built-in logos: " + BRAINPLAY_LOGO + ", " + BRAINPLAY_ICON + ")");
        }
        return path;
    }

    private static synchronized Path builtInLogo(String name) {
        return EXTRACTED_LOGOS.computeIfAbsent(name, key -> {
            try (InputStream stream = ConverterOptions.class.getResourceAsStream("logos/" + key + ".png")) {
                if (stream == null) {
                    throw new IllegalStateException("Missing built-in logo: " + key);
                }
                Path file = Files.createTempFile("md2pdf-" + key + "-", ".png");
                file.toFile().deleteOnExit();
                Files.copy(stream, file, StandardCopyOption.REPLACE_EXISTING);
                return file;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static String value(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }
}
