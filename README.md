# SiteGen

Yet another simple static site generator... that works.

## Install

To build sitegen from source, you can run the following commands in your terminal:

```bash
git clone https://github.com/aecio/sitegen.git
cd sitegen
./gradlew clean installDist
```

which will generate an installation package under sitegen/build/install/. You can then make SiteGen command line available in the terminal by adding it to the PATH:

```bash
export SITEGEN_HOME="{path-to-cloned-sitegen-repository}/build/install/sitegen"
export PATH="$SITEGEN_HOME/bin:$PATH"
```

## Usage

Files should be created using the following convention:

```c
.
└── src
│   ├── pages  // create your pages here
│   │   ├── index.html
│   │   ├── page1.html
│   ├── data   // data files (YAML or JSON) available in templates
│   │   └── publications.yml
│   ├── static // any static assets goes here
│   │   ├.. any-file.pdf
│   │   ├── css
│   │   │   └── style.css
│   │   ├── img
│   │   │   └── logo.jpg
│   └── templates  // templates for your pages goes here
│       └── mytemplate.mustache
└── output // Website will be generated here.
    │.. index.html
    │.. page1.html
    └── static // Static folder will be copied here
```

Then, run `sitegen` on the root directory of your project. `sitegen` is going to compile the web site and run a web server. Navigate to  [http://localhost:8080](http://localhost:8080) to view the result. If you change any file while the web server
is running, then the changes will be detected automatically and the web site
will recompiled.

## Templates

Currently, the following template engines are supported:
- Mustache
- Markdown
- Freemaker

## Data files

Any YAML (`.yml`, `.yaml`) or JSON (`.json`) file in `src/data` is loaded and
made available to all templates and pages as `data.<filename>` (the file name
without its extension). For example, given `src/data/publications.yml`:

```yaml
- title: Paper One
  venue: SIGMOD
- title: Paper Two
  venue: VLDB
```

a page can list its entries with:

```mustache
<ul>
{{#data.publications}}
  <li>{{title}} ({{venue}})</li>
{{/data.publications}}
</ul>
```

The data folder can be changed with the `data_path` option in `sitegen.yml`.

## Partials

Mustache templates and pages can include other template files from the
templates folder using partials: `{{> name}}` includes the file
`src/templates/name.mustache`. Partial names are always relative to the
templates folder, so `{{> partials/sidebar}}` includes
`src/templates/partials/sidebar.mustache`, whichever file it is used in.
A partial is rendered with the same context as the template that includes it.
In `watch` mode, only changes to files directly in the templates folder (not
in its subfolders) trigger a rebuild.
