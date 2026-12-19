package com.documind.sources;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class RouteExtractor {
    public record Route(String kind, String label, String verb, String path,
                        int firstLine, int lastLine, String issue) {}

    private static final Set<String> MAPPINGS = Set.of("GetMapping", "PostMapping",
            "PutMapping", "PatchMapping", "DeleteMapping", "RequestMapping");
    private static final Pattern CLAIM = Pattern.compile(
            "^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS|TRACE)\\s+(/\\S*)$");

    List<Route> markdown(String text) {
        List<Route> claims = new ArrayList<>();
        String heading = "Document";
        String[] lines = text.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.startsWith("#")) heading = line.replaceFirst("^#+\\s*", "");
            var match = CLAIM.matcher(line.replaceFirst("^[-*] +", "").replace("`", ""));
            if (match.matches()) {
                claims.add(new Route("GUIDE", heading, match.group(1), match.group(2), i + 1, i + 1, null));
            }
        }
        return claims;
    }

    List<Route> javaRoutes(String text) {
        var config = new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21);
        var parsed = new JavaParser(config).parse(text);
        if (!parsed.isSuccessful()) {
            throw new IllegalArgumentException("Cannot parse Java 21 source");
        }
        List<Route> routes = new ArrayList<>();
        for (var type : parsed.getResult().orElseThrow().findAll(ClassOrInterfaceDeclaration.class)) {
            if (!type.isAnnotationPresent("RestController") && !type.isAnnotationPresent("Controller")) continue;
            var bases = mappings(type);
            for (var method : type.getMethods()) {
                var annotations = mappings(method);
                if (annotations.isEmpty()) continue;
                String handler = type.getFullyQualifiedName().orElse(type.getNameAsString())
                        + "." + method.getSignature().asString();
                Node start = bases.isEmpty() ? annotations.getFirst() : bases.getFirst();
                int first = start.getBegin().orElseThrow().line;
                int last = method.getName().getBegin().orElseThrow().line;
                try {
                    if (bases.size() > 1 || annotations.size() != 1) {
                        throw new IllegalArgumentException("Multiple mappings");
                    }
                    String base = "";
                    if (!bases.isEmpty()) {
                        if (!name(bases.getFirst()).equals("RequestMapping")
                                || attribute(bases.getFirst(), "method") != null) {
                            throw new IllegalArgumentException("Class method constraint");
                        }
                        base = path(bases.getFirst());
                    }
                    var mapping = annotations.getFirst();
                    routes.add(new Route("CODE", handler, verb(mapping), join(base, path(mapping)), first, last, null));
                } catch (IllegalArgumentException unsupported) {
                    routes.add(new Route("CODE", handler, null, null, first, last, unsupported.getMessage()));
                }
            }
        }
        return routes;
    }

    private static String name(AnnotationExpr annotation) {
        return annotation.getName().getIdentifier();
    }

    private static List<AnnotationExpr> mappings(NodeWithAnnotations<?> node) {
        return node.getAnnotations().stream().filter(a -> MAPPINGS.contains(name(a))).toList();
    }

    private static Expression attribute(AnnotationExpr annotation, String key) {
        if (annotation.isSingleMemberAnnotationExpr() && key.equals("value")) {
            return annotation.asSingleMemberAnnotationExpr().getMemberValue();
        }
        if (!annotation.isNormalAnnotationExpr()) return null;
        return annotation.asNormalAnnotationExpr().getPairs().stream()
                .filter(pair -> pair.getNameAsString().equals(key))
                .map(pair -> pair.getValue()).findFirst().orElse(null);
    }

    private static String path(AnnotationExpr annotation) {
        Expression path = attribute(annotation, "path");
        Expression value = attribute(annotation, "value");
        if (path != null && value != null) throw new IllegalArgumentException("Ambiguous path");
        Expression literal = path == null ? value : path;
        if (literal == null) return "";
        if (!literal.isStringLiteralExpr()) throw new IllegalArgumentException("Expected one literal path");
        String result = literal.asStringLiteralExpr().asString();
        if (result.contains("$" + "{") || result.contains("#{")) {
            throw new IllegalArgumentException("Runtime path expression");
        }
        return result;
    }

    private static String verb(AnnotationExpr annotation) {
        if (!name(annotation).equals("RequestMapping")) {
            return name(annotation).replace("Mapping", "").toUpperCase(Locale.ROOT);
        }
        Expression method = attribute(annotation, "method");
        if (method == null || !method.toString().matches("(RequestMethod\\.)?(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS|TRACE)")) {
            throw new IllegalArgumentException("Expected one explicit HTTP method");
        }
        return method.toString().replace("RequestMethod.", "");
    }

    static String join(String base, String child) {
        String parent = base.isEmpty() || base.startsWith("/") ? base : "/" + base;
        if (child.isEmpty()) return parent.isEmpty() ? "/" : parent;
        return parent.replaceFirst("/+$", "") + "/" + child.replaceFirst("^/+", "");
    }
}
