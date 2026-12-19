# markdown-2-pdf

Converts Markdown documents to PDF, one PDF per `.md` file. Each PDF gets a cover page (logo, the document's first `# ` title and the date), a logo in the header, and a logo and disclaimer in the footer of every other page. The BrainPlay Solutions logos are inside the JAR and used by default.

Markdown support: GitHub-style tables, task lists, strikethrough and autolinks. Images are resolved relative to the Markdown file.

Headings are moved to the next page when there is too little space left: main headings (`#`) require 12 lines of normal text, second-level headings (`##`) require 8 lines, and third-level headings (`###`) require 4 lines.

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

| Option | Effect | Default |
|---|---|---|
| `--cover-logo <logo>` | Logo on the cover page | `brainplaysolutions` |
| `--header-logo <logo>` | Logo at the top right of the other pages | `brainplaysolutions` |
| `--footer-logo <logo>` | Logo at the bottom left of the other pages | `brainplaysolutions-image` |
| `--footer-disclaimer <text>` | Footer text; `none` removes it | BrainPlay Solutions confidentiality notice |
| `--exclude <folder>` | Folder name to skip; repeat for more | none |
| `--clean` | Delete the output folder before writing | off |

A `<logo>` is a path to an image file, one of the logos built into the JAR, or `none` to leave that place empty.

Built-in logos:

- `brainplaysolutions`: the BrainPlay Solutions logo with the name
- `brainplaysolutions-image`: the BrainPlay Solutions symbol only

### Language of the date

The cover date follows the file-name suffix: `-pt-PT.md` and `-pt.md` give Portuguese, `-es-ES.md` Spanish, and any other name English.

### Example

```
java -jar markdown-2-pdf.jar docs build/pdf \
  --cover-logo docs/logos/product.png \
  --header-logo docs/logos/product.png \
  --exclude logos
```
