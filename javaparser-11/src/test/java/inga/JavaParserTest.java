package inga;

import inga.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class JavaParserTest {
    private JavaParser parser;

    @BeforeEach
    void setUp() {
        parser = new JavaParser();
    }

    @Test
    void parseClass() {
        var tree = parser.parse(readFile("java/Class.java"), false, "");
        var file = findChild(tree, "COMPILATION_UNIT");

        JCPackageDecl jcPackage = findChild(file, "PACKAGE");
        assertThat(jcPackage.getPackageName()).isEqualTo("fixtures.java");

        JCClassDecl jcClass = findChild(file, "CLASS");
        assertThat(jcClass.getName()).isEqualTo("Class");

        JCVariableDecl method = findChild(jcClass, "METHOD");
        assertThat(method.getName()).isEqualTo("method");
    }

    @Test
    void removeDiamondOperatorFromNewClass() {
        var tree = parser.parse(readFile("java/ClassDiamondOperator.java"), false, "");
        var file = findChild(tree, "COMPILATION_UNIT");
        JCClassDecl jcClass = findChild(file, "CLASS");
        JCVariableDecl method = findChild(jcClass, "METHOD");
        JCVariableDecl newClass = findChild(findChild(findChild(method, "BLOCK"), "VARIABLE"), "NEW_CLASS");

        assertThat(newClass.getName()).isEqualTo("ArrayList");
    }

    @Test
    void parseOverloadMethods() {
        var tree = parser.parse(readFile("java/Class.java"), false, "");
        var file = findChild(tree, "COMPILATION_UNIT");
        JCClassDecl jcClass = findChild(file, "CLASS");
        List<JCVariableDecl> methods = findChildren(jcClass, "METHOD");
        List<JCVariableDecl> overloadMethods = methods
                .stream()
                .filter(d -> d.getName().equals("methodOverload")).collect(Collectors.toList());

        JCExpression intType = findChild(findChild(overloadMethods.get(0), "VARIABLE"), "PRIMITIVE_TYPE");
        assertThat(intType.getName()).isEqualTo("INT");

        JCExpression longType = findChild(findChild(overloadMethods.get(1), "VARIABLE"), "PRIMITIVE_TYPE");
        assertThat(longType.getName()).isEqualTo("LONG");

        JCExpression stringType = findChild(findChild(overloadMethods.get(2), "VARIABLE"), "IDENTIFIER");
        assertThat(stringType.getName()).isEqualTo("String");
    }

    @Test
    void parseConstructor() {
        var tree = parser.parse(readFile("java/ClassConstructor.java"), false, "");
        var file = findChild(tree, "COMPILATION_UNIT");
        JCClassDecl jcClass = findChild(file, "CLASS");
        JCVariableDecl constructor = findChild(jcClass, "METHOD");

        assertThat(constructor.getName()).isEqualTo("Class");
    }

    @Nested
    class Spring {
        @Test
        void parseGetMethod() {
            var tree = parser.parse(readFile("spring/RestController.java"), false, "");
            var file = findChild(tree, "COMPILATION_UNIT");
            JCClassDecl jcClass = findChild(file, "CLASS");

            List<JCExpression> annotations = findChildren(findChild(jcClass, "MODIFIERS"), "ANNOTATION");
            assertThat(annotations)
                    .extracting(JCExpression::getName)
                    .containsExactly("RestController", "RequestMapping");
            assertThat(annotations.get(0).getChildren())
                    .isEmpty();
            assertThat(annotations.get(1).getChildren())
                    .extracting(JCTree::getType)
                    .containsExactly("ASSIGNMENT");
        }
    }

    @Test
    void includesAnonymousCallbacksAndControlFlowExpressions() {
        var tree = parser.parse(readFile("java/Callbacks.java"), true, "");
        var nodes = new ArrayList<JCTree>();
        collect(tree, nodes);
        var callbacks = nodes.stream()
                .filter(node -> node instanceof JCClassDecl && ((JCClassDecl) node).getName().isEmpty())
                .map(node -> ((JCClassDecl) node).getFqName())
                .collect(Collectors.toList());
        assertThat(callbacks).containsExactly("fixtures.java.Callbacks$1", "fixtures.java.Callbacks$2");
        var references = nodes.stream()
                .filter(node -> node instanceof JCVariableDecl && node.getType().equals("IDENTIFIER"))
                .map(node -> ((JCVariableDecl) node).getFqName())
                .filter("fixtures.java.Callbacks.changed"::equals)
                .collect(Collectors.toList());
        assertThat(references).hasSize(8);
    }

    private void collect(JCTree node, List<JCTree> nodes) {
        nodes.add(node);
        for (JCTree child : node.getChildren()) {
            collect(child, nodes);
        }
    }

    private <T extends JCTree> T findChild(JCTree tree, String type) {
        return (T) tree.getChildren().stream().filter(e -> e.getType().equals(type)).findFirst().get();
    }

    private <T extends JCTree> List<T> findChildren(JCTree tree, String type) {
        return (List<T>) tree.getChildren().stream().filter(e -> e.getType().equals(type)).collect(Collectors.toList());
    }

    private Path readFile(String path) {
        return Paths.get(getClass().getClassLoader().getResource("fixtures/" + path).getFile());
    }
}