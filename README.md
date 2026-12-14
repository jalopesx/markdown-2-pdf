# markdown-2-pdf

Converts Markdown documents to PDF, one PDF per `.md` file. Each PDF gets a cover page (logo, the document's first `# ` title and the date), and can have a logo in the header and a logo and text in the footer of every other page.

Markdown support: GitHub-style tables, task lists, strikethrough and autolinks. Images are resolved relative to the Markdown file.

## Build

Requires Java 17 or later and Maven 3.9.

```
mvn package
```

This produces `target/markdown-2-pdf.jar`, with every dependency inside.

## Use

```
java -jar markdown-2-pdf.jar <input> <output> [options]
```

- `<input>` is a Markdown file, or a folder whose `.md` files are converted, subfolders included.
- `<output>` is the folder for the PDFs. The input's folder structure is kept.

| Option | Effect |
|---|---|
| `--header-logo <image>` | Logo at the top right of every page after the cover |
| `--cover-logo <image>` | Logo on the cover (default: the header logo) |
| `--footer-logo <image>` | Logo at the bottom left of every page after the cover |
| `--footer-text <text>` | Text in the footer, such as a confidentiality notice |
| `--css <file>` | Extra stylesheet, applied after the built-in one |
| `--exclude <folder>` | Folder name to skip; repeat for more |
| `--no-cover` | Do not add a cover page |
| `--clean` | Delete the output folder before writing |

Without options, the PDFs have a cover with the title and date and no header or footer.

### Language of the date

The cover date follows the file-name suffix: `-pt-PT.md` and `-pt.md` give Portuguese, `-es-ES.md` Spanish, and any other name English.

### Example

```
java -jar markdown-2-pdf.jar docs build/pdf \
  --header-logo docs/logos/product.png \
  --footer-logo docs/logos/company.png \
  --footer-text "Confidential. All rights reserved." \
  --exclude logos
```
