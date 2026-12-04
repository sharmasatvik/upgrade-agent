package com.springai.upgradeagent.scan;

import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Scans a repository for dependencies and pom file.
 */
@Component
public class RepoScanner {

    /**
     * javax packages that moved to jakarta. javax.sql, javax.crypto etc. are
     * still in the JDK.
     */
    private static final Pattern JAKARTA_BOUND_JAVAX = Pattern.compile(
            "^import\\s+(static\\s+)?javax\\.(persistence|servlet|validation|transaction|xml\\.bind|inject|ws\\.rs"
                    + "|annotation\\.(PostConstruct|PreDestroy|Resource))\\b",
            Pattern.MULTILINE);

    private static final Map<Pattern, String> CODE_RISKS = Map.of(
            Pattern.compile("extends\\s+WebSecurityConfigurerAdapter"),
            "WebSecurityConfigurerAdapter is removed (Spring Security 6+); needs a SecurityFilterChain bean",
            Pattern.compile("\\.antMatchers\\("),
            "antMatchers() is removed (Spring Security 6+); use requestMatchers()",
            Pattern.compile("import\\s+springfox\\."),
            "Springfox Swagger does not work on Boot 3+; replace with springdoc-openapi",
            Pattern.compile("@RunWith\\(SpringRunner\\.class\\)"),
            "JUnit 4 tests with SpringRunner; JUnit 4 support is deprecated in Spring Framework 7",
            Pattern.compile("import\\s+org\\.springframework\\.boot\\.test\\.mock\\.mockito\\.MockBean"),
            "@MockBean is removed in Boot 4; use @MockitoBean");

    /**
     * Confirms whether the file path is the actual source or not.
     *
     * @param relative The relative path of the file.
     *
     * @return {@code true} if it is the actual source, {@code false} otherwise.
     */
    private static boolean isSource(final Path relative) {
        for (final var part : relative) {
            final var name = part.toString();

            if (name.equals("target") || name.startsWith(".")) {
                return false;
            }
        }

        return true;
    }

    /**
     * The relative path of the file.
     *
     * @param repo The repository from where to read.
     * @param file The file path.
     *
     * @return The relative path of the file.
     */
    static String relative(final Path repo, final Path file) {
        return repo.relativize(file)
                   .toString()
                   .replace('\\', '/');
    }

    /**
     * Reads a file from the specified path.
     *
     * @param file The file to read.
     *
     * @return The file read from.
     *
     * @throws IOException if there is any error.
     */
    static String read(final Path file) throws IOException {
        return Files.readString(file);
    }

    /**
     * Scans the files for any reference to the above libraries.
     *
     * @param repo The repository to scan.
     *
     * @return The findings of the scan.
     *
     * @throws IOException if the file cannot be read or faces any issues.
     */
    public RepoFacts scan(final Path repo) throws IOException {
        final var pom = repo.resolve("pom.xml");

        if (!Files.exists(pom)) {
            throw new UnsupportedOperationException("Only Maven projects are supported (no pom.xml in " + repo + ")");
        }

        final var model = readPom(pom);

        List<Path> javaFiles;

        try (final var paths = Files.walk(repo)) {
            javaFiles = paths.filter(p -> p.toString().endsWith(".java"))
                             .filter(p -> isSource(repo.relativize(p)))
                             .toList();
        }

        int javaxImports = 0;

        List<String> javaxFiles = new ArrayList<>();

        Set<String> risks = new TreeSet<>();

        for (final var file : javaFiles) {
            final var source = read(file);

            long count = JAKARTA_BOUND_JAVAX.matcher(source).results().count();

            if (count > 0) {
                javaxImports += (int) count;
                javaxFiles.add(relative(repo, file));
            }

            CODE_RISKS.forEach((pattern, risk) -> {
                if (pattern.matcher(source).find()) {
                    risks.add(risk);
                }
            });
        }

        Path factories = repo.resolve("src/main/resources/META-INF/spring.factories");
        if (Files.exists(factories) && read(factories).contains("EnableAutoConfiguration")) {
            risks.add("Auto-configuration is registered in spring.factories; Boot 3+ needs "
                    + "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");
        }

        return new RepoFacts(javaVersion(model)
                , springBootVersion(model)
                , model.getDependencies()
                       .stream()
                       .map(d -> coordinates(model, d))
                       .toList()
                , javaFiles.size()
                , javaxImports
                , javaxFiles
                , List.copyOf(risks));
    }

    /**
     * Reads the pom file.
     *
     * @param pom The path of the pom file.
     *
     * @return The structured in-built built model provided by maven.
     *
     * @throws IOException if there are file errors.
     */
    private Model readPom(final Path pom) throws IOException {
        try (final var reader = Files.newBufferedReader(pom)) {
            return new MavenXpp3Reader().read(reader);
        } catch (final XmlPullParserException e) {
            throw new IOException("Invalid pom.xml: " + e.getMessage(), e);
        }
    }

    /**
     * Extracts the Java version from the {@link Model}.
     *
     * @param model The model from where the java version is to be extracted.
     *
     * @return The Java version.
     */
    private String javaVersion(final Model model) {
        final var properties = model.getProperties();
        return Stream.of("java.version"
                             , "maven.compiler.release"
                             , "maven.compiler.source")
                     .map(properties::getProperty)
                     .filter(Objects::nonNull)
                     .findFirst()
                     .orElse("not set (JDK default)");
    }

    /**
     * Extracts the spring-boot version from the model.
     *
     * @param model The model from where the spring-boot version is to be
     *              extracted.
     *
     * @return The spring-boot version.
     */
    private String springBootVersion(final Model model) {
        final var parent = model.getParent();

        if (parent != null && "org.springframework.boot".equals(parent.getGroupId())) {
            return parent.getVersion();
        }

        if (model.getDependencyManagement() != null) {
            for (Dependency d : model.getDependencyManagement().getDependencies()) {
                if ("spring-boot-dependencies".equals(d.getArtifactId())) {
                    return resolve(model, d.getVersion());
                }
            }
        }

        return "unknown";
    }

    /**
     * Extracts the dependencies from the model.
     *
     * @param model      The model from where the dependencies are to be extracted.
     * @param dependency The dependency model from where the dependencies are to
     *                   be extracted.
     *
     * @return The coordinates of the dependency.
     */
    private String coordinates(final Model model, final Dependency dependency) {
        final var base = dependency.getGroupId() + ":" + dependency.getArtifactId();

        return dependency.getVersion() == null ? base : base + ":" + resolve(model, dependency.getVersion());
    }

    /**
     * Turns ${some.version} into the value from <properties>, if it's there.
     */
    private String resolve(final Model model, final String value) {
        if (value != null && value.startsWith("${") && value.endsWith("}")) {
            final var resolved = model.getProperties()
                                      .getProperty(value.substring(2, value.length() - 1));

            return resolved != null ? resolved : value;
        }

        return value;
    }
}
