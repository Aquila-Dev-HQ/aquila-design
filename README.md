# aquila-design

`aquila-design` is the design system module of Aquila CMS, a headless content management system for Java websites built
with Spring Boot. A site's design values (colours, spacing, radius, typography, layout and a shadow) are written in Sass
and compiled by the site's own Maven build into one stylesheet, with CSS custom properties and a small set of base
styles. During development, a "Design" screen in the CMS's admin edits the values, shows a preview, writes the site's
values file and compiles it.

The documentation is at <https://docs.aquila-cms.dev>: how to add the module to a site, every value, the Design screen
and using the values in your own Sass.

The other repositories:

- [`aquila-cms`](https://github.com/Aquila-Dev-HQ/aquila-cms): the platform, which this module builds on.
- [`aquila-page`](https://github.com/Aquila-Dev-HQ/aquila-page): the pages module.
- [`aquila-components`](https://github.com/Aquila-Dev-HQ/aquila-components): the components module, ready-made blocks for pages.
- [`aquila-cli`](https://github.com/Aquila-Dev-HQ/aquila-cli): the `aquila` command-line tool, which creates and runs sites.
- [`aquila-demo`](https://github.com/Aquila-Dev-HQ/aquila-demo): a complete site using the platform and the pages module.
- [`aquila-cms-docs`](https://github.com/Aquila-Dev-HQ/aquila-cms-docs): the documentation site.

Licence: Apache License 2.0 (see [`LICENSE`](LICENSE)).

Version 0.1.0 is built for the platform's release 0.1.0, and like the platform it is for Linux.

## Adding it to a site

1. Add the dependency to the site's `pom.xml`:

   ```xml
   <dependency>
     <groupId>dev.aquila-cms</groupId>
     <artifactId>aquila-design</artifactId>
     <version>0.1.0</version>
   </dependency>
   ```

2. Add the two build steps that unpack the module's Sass and compile `src/main/sass`, write `site.scss` and
   `_values.scss`, and link `/css/site.css` from your pages. All of it is in
   [Overview and installing](https://docs.aquila-cms.dev/design/overview).
3. To use the Design screen on your own machine, start the site with `AQUILA_DESIGN_EDITOR_ENABLED=true aquila run`.
   It writes into the site's code: never switch it on where the built jar runs.

## Building this module

You need a JDK, version 25 or newer, Maven and, the first time, the network. In this folder:

```sh
mvn clean verify    # builds and tests the Sass, the Java code and the admin screen
mvn clean install   # the same, and puts the jar into ~/.m2 for a site on this machine
```

The build downloads Node into `target/` for the admin screen (in `admin/`) and the Dart Sass compiler for the Sass (in
`src/main/resources/META-INF/aquila-sass/`). The jar holds the Sass as it is: each site compiles it with its own values.
A jar you build yourself has the version in `pom.xml`; name that version in the site.
