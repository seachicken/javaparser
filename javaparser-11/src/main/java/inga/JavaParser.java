package inga;

import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.util.JavacTask;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.TypeTag;
import inga.model.*;

import javax.lang.model.element.Modifier;
import javax.tools.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class JavaParser implements Parser {
    private String className = "";

    public JCTree parse(Path path, boolean withAnalyze, String classPath) {
        className = "";
        var compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(null, null, null)) {
            var objects = fileManager.getJavaFileObjects(path.toFile());
            DiagnosticListener<JavaFileObject> silence = diagnostic -> {};
            List<String> options = null;
            if (withAnalyze) {
                options = Arrays.asList(
                        "-classpath", classPath,
                        "-proc:none"
                );
            }
            var task = (JavacTask) compiler.getTask(null, fileManager, silence, options, null, objects);
            var tree = new JCTree();
            for (var unit : task.parse()) {
                if (withAnalyze) {
                    task.analyze();
                }
                tree.setChildren(
                        Collections.singletonList(parse(
                                (com.sun.tools.javac.tree.JCTree) unit,
                                (com.sun.tools.javac.tree.JCTree.JCCompilationUnit) unit
                        )));
            }
            return tree;
        } catch (IllegalStateException e) {
            e.printStackTrace(System.err);
            return null;
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private JCTree parse(com.sun.tools.javac.tree.JCTree tree,
                         com.sun.tools.javac.tree.JCTree.JCCompilationUnit root) {
        if (tree instanceof com.sun.tools.javac.tree.JCTree.JCPackageDecl) {
            var packageDecl = (com.sun.tools.javac.tree.JCTree.JCPackageDecl) tree;
            return new JCPackageDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    packageDecl.getPackageName().toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCImport) {
            var jcImport = (com.sun.tools.javac.tree.JCTree.JCImport) tree;
            return new JCImport(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    jcImport.getQualifiedIdentifier().toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCClassDecl) {
            var classDecl = (com.sun.tools.javac.tree.JCTree.JCClassDecl) tree;
            String enclosingClassName = className;
            className = classDecl.name.toString();
            try {
                return new JCClassDecl(
                        tree.getKind().name(),
                        tree.getPreferredPosition(),
                        tree.getStartPosition(),
                        tree.getEndPosition(root.endPositions),
                        getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                        classDecl.name.toString(),
                        classDecl.implementing.stream().map(Object::toString).collect(Collectors.toList()),
                        classDecl.sym == null ? "" : classDecl.sym.flatName().toString()
                );
            } finally {
                className = enclosingClassName;
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCNewClass) {
            var newClass = (com.sun.tools.javac.tree.JCTree.JCNewClass) tree;
            String name;
            if (newClass.clazz instanceof com.sun.tools.javac.tree.JCTree.JCTypeApply) {
                var typeApply = (com.sun.tools.javac.tree.JCTree.JCTypeApply) newClass.clazz;
                name = typeApply.clazz.toString();
            } else {
                name = newClass.clazz.toString();
            }
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    name,
                    getFqName(newClass)
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMethodDecl) {
            var methodDecl = (com.sun.tools.javac.tree.JCTree.JCMethodDecl) tree;
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    normarizeMethodName(methodDecl.name.toString(), className),
                    getFqName(methodDecl)
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMemberReference) {
            var memberReference = (com.sun.tools.javac.tree.JCTree.JCMemberReference) tree;
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    normarizeMethodName(memberReference.name.toString(), memberReference.expr.toString()),
                    getFqName(memberReference)
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCVariableDecl) {
            var variableDecl = (com.sun.tools.javac.tree.JCTree.JCVariableDecl) tree;
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    variableDecl.name.toString(),
                    getFqClassName(variableDecl.type)
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCTypeApply) {
            var typeApply = (com.sun.tools.javac.tree.JCTree.JCTypeApply) tree;
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    typeApply.clazz.toString(),
                    ""
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCFieldAccess) {
            var fieldAccess = (com.sun.tools.javac.tree.JCTree.JCFieldAccess) tree;
            return new JCVariableDecl(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    fieldAccess.name.toString(),
                    getFqName(fieldAccess)
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCPrimitiveTypeTree) {
            var primitiveTypeTree = (com.sun.tools.javac.tree.JCTree.JCPrimitiveTypeTree) tree;
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    primitiveTypeTree.typetag.name()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCLiteral) {
            var literal = (com.sun.tools.javac.tree.JCTree.JCLiteral) tree;
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    literal.value == null ? "" : literal.value.toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCIdent) {
            var ident = (com.sun.tools.javac.tree.JCTree.JCIdent) tree;
            if (ident.sym instanceof com.sun.tools.javac.code.Symbol.MethodSymbol) {
                return new JCVariableDecl(
                        tree.getKind().name(), tree.getPreferredPosition(), tree.getStartPosition(),
                        tree.getEndPosition(root.endPositions), Collections.emptyList(),
                        ident.name.toString(), methodFqName((com.sun.tools.javac.code.Symbol.MethodSymbol) ident.sym)
                );
            }
            if (ident.sym instanceof com.sun.tools.javac.code.Symbol.VarSymbol &&
                    ident.sym.owner instanceof com.sun.tools.javac.code.Symbol.ClassSymbol) {
                return new JCVariableDecl(
                        tree.getKind().name(), tree.getPreferredPosition(), tree.getStartPosition(),
                        tree.getEndPosition(root.endPositions), Collections.emptyList(),
                        ident.name.toString(), ident.sym.owner.flatName() + "." + ident.name
                );
            }
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    ident.name.toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCArrayTypeTree) {
            var arrayType = (com.sun.tools.javac.tree.JCTree.JCArrayTypeTree) tree;
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    arrayType.getType().toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCAnnotation) {
            var annotation = (com.sun.tools.javac.tree.JCTree.JCAnnotation) tree;
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    annotation.annotationType.toString()
            );
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCModifiers) {
            var modifiers = (com.sun.tools.javac.tree.JCTree.JCModifiers) tree;
            return new JCExpression(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList()),
                    modifiers.getFlags().stream().map(Modifier::name).collect(Collectors.joining(","))
            );
        } else {
            return new JCTree(
                    tree.getKind().name(),
                    tree.getPreferredPosition(),
                    tree.getStartPosition(),
                    tree.getEndPosition(root.endPositions),
                    getChildren(tree).stream().map(n -> parse(n, root)).collect(Collectors.toList())
            );
        }
    }

    private List<com.sun.tools.javac.tree.JCTree> getChildren(com.sun.tools.javac.tree.JCTree tree) {
        var results = new ArrayList<com.sun.tools.javac.tree.JCTree>();
        if (tree instanceof com.sun.tools.javac.tree.JCTree.JCCompilationUnit) {
            var unit = (com.sun.tools.javac.tree.JCTree.JCCompilationUnit) tree;
            results.addAll(unit.defs);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCClassDecl) {
            var classDecl = (com.sun.tools.javac.tree.JCTree.JCClassDecl) tree;
            results.add(classDecl.mods);
            if (classDecl.extending != null) {
                results.add(classDecl.extending);
            }
            results.addAll(classDecl.defs);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCNewClass) {
            var newClass = (com.sun.tools.javac.tree.JCTree.JCNewClass) tree;
            if (newClass.encl != null) {
                results.add(newClass.encl);
            }
            results.addAll(newClass.args);
            if (newClass.def != null) {
                results.add(newClass.def);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCNewArray) {
            var newArray = (com.sun.tools.javac.tree.JCTree.JCNewArray) tree;
            results.addAll(newArray.dims);
            if (newArray.elems != null) {
                results.addAll(newArray.elems);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMethodDecl) {
            var methodDecl = (com.sun.tools.javac.tree.JCTree.JCMethodDecl) tree;
            results.add(methodDecl.mods);
            results.addAll(methodDecl.params);
            if (methodDecl.body != null) {
                results.add(methodDecl.body);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMemberReference) {
            var reference = (com.sun.tools.javac.tree.JCTree.JCMemberReference) tree;
            results.add(reference.expr);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCLambda) {
            var lambda = (com.sun.tools.javac.tree.JCTree.JCLambda) tree;
            results.addAll(lambda.params);
            if (lambda.body != null) {
                results.add(lambda.body);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCVariableDecl) {
            var variableDecl = (com.sun.tools.javac.tree.JCTree.JCVariableDecl) tree;
            results.add(variableDecl.mods);
            if (variableDecl.vartype != null) {
                results.add(variableDecl.vartype);
            }
            if (variableDecl.init != null) {
                results.add(variableDecl.init);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCIf) {
            var jcIf = (com.sun.tools.javac.tree.JCTree.JCIf) tree;
            if (jcIf.cond != null) {
                results.add(jcIf.cond);
            }
            if (jcIf.thenpart != null) {
                results.add(jcIf.thenpart);
            }
            if (jcIf.elsepart != null) {
                results.add(jcIf.elsepart);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCAssign) {
            var jcAssign = (com.sun.tools.javac.tree.JCTree.JCAssign) tree;
            if (jcAssign.lhs != null) {
                results.add(jcAssign.lhs);
            }
            if (jcAssign.rhs != null) {
                results.add(jcAssign.rhs);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCReturn) {
            var jcReturn = (com.sun.tools.javac.tree.JCTree.JCReturn) tree;
            if (jcReturn.expr != null) {
                results.add(jcReturn.expr);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCTry) {
            var jcTry = (com.sun.tools.javac.tree.JCTree.JCTry) tree;
            results.addAll(jcTry.resources);
            results.add(jcTry.body);
            results.addAll(jcTry.catchers);
            if (jcTry.finalizer != null) {
                results.add(jcTry.finalizer);
            }
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCWhileLoop) {
            var loop = (com.sun.tools.javac.tree.JCTree.JCWhileLoop) tree;
            results.add(loop.cond);
            results.add(loop.body);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCDoWhileLoop) {
            var loop = (com.sun.tools.javac.tree.JCTree.JCDoWhileLoop) tree;
            results.add(loop.body);
            results.add(loop.cond);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCBlock) {
            var block = (com.sun.tools.javac.tree.JCTree.JCBlock) tree;
            results.addAll(block.stats);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCExpressionStatement) {
            var expressionStatement = (com.sun.tools.javac.tree.JCTree.JCExpressionStatement) tree;
            results.add(expressionStatement.expr);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMethodInvocation) {
            var methodInvocation = (com.sun.tools.javac.tree.JCTree.JCMethodInvocation) tree;
            results.add(methodInvocation.meth);
            results.addAll(methodInvocation.args);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCFieldAccess) {
            var fieldAccess = (com.sun.tools.javac.tree.JCTree.JCFieldAccess) tree;
            results.add(fieldAccess.selected);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCModifiers) {
            var modifiers = (com.sun.tools.javac.tree.JCTree.JCModifiers) tree;
            results.addAll(modifiers.annotations);
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCAnnotation) {
            var annotation = (com.sun.tools.javac.tree.JCTree.JCAnnotation) tree;
            results.addAll(annotation.args);
        } else {
            // Let javac enumerate direct children for expressions and statements
            // that do not require the explicit parser representation above.
            tree.accept(new com.sun.tools.javac.tree.TreeScanner() {
                @Override
                public void scan(com.sun.tools.javac.tree.JCTree child) {
                    // Wildcard bound markers are internal javac nodes without a public Tree.Kind.
                    if (child != null && !(child instanceof com.sun.tools.javac.tree.JCTree.TypeBoundKind)) {
                        results.add(child);
                    }
                }
            });
        }
        return results;
    }

    private String getFqName(com.sun.tools.javac.tree.JCTree tree) {
        if (tree.type == null) {
            return "";
        }

        if (tree instanceof com.sun.tools.javac.tree.JCTree.JCNewClass) {
            var newClass = (com.sun.tools.javac.tree.JCTree.JCNewClass) tree;
            if (newClass.constructor instanceof com.sun.tools.javac.code.Symbol.MethodSymbol) {
                return methodFqName((com.sun.tools.javac.code.Symbol.MethodSymbol) newClass.constructor);
            }
            return getFqClassName(newClass.type) + "." + newClass.type.tsym.name
                    + (newClass.args.isEmpty() ? "" : "-")
                    + newClass.args.stream().map(a -> getFqClassName(a.type)).collect(Collectors.joining("-"));
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCFieldAccess) {
            var fieldAccess = (com.sun.tools.javac.tree.JCTree.JCFieldAccess) tree;
            if (fieldAccess.sym instanceof com.sun.tools.javac.code.Symbol.MethodSymbol) {
                return methodFqName((com.sun.tools.javac.code.Symbol.MethodSymbol) fieldAccess.sym);
            }
            if (fieldAccess.sym instanceof com.sun.tools.javac.code.Symbol.VarSymbol &&
                    fieldAccess.sym.owner instanceof com.sun.tools.javac.code.Symbol.ClassSymbol) {
                return fieldAccess.sym.owner.flatName() + "." + fieldAccess.name;
            }
            return getFqClassName(fieldAccess.selected.type) + "." + fieldAccess.name.toString()
                    + (fieldAccess.type.getParameterTypes().isEmpty() ? "" : "-")
                    + fieldAccess.type.getParameterTypes().stream().map(this::getFqClassName).collect(Collectors.joining("-"));
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMemberReference) {
            var memberReference = (com.sun.tools.javac.tree.JCTree.JCMemberReference) tree;
            if (memberReference.sym instanceof com.sun.tools.javac.code.Symbol.MethodSymbol) {
                com.sun.tools.javac.code.Symbol.MethodSymbol method = (com.sun.tools.javac.code.Symbol.MethodSymbol) memberReference.sym;
                return methodFqName(method);
            }
            if (memberReference.expr.type == null) {
                return "";
            }

            return getFqClassName(memberReference.expr.type) + "." + normarizeMethodName(memberReference.name.toString(), getClassName(memberReference.expr.type))
                    + (memberReference.mode == MemberReferenceTree.ReferenceMode.INVOKE
                    ? (memberReference.type.allparams().isEmpty() ? "" : "-") + memberReference.type.allparams().stream().map(this::getFqClassName).collect(Collectors.joining("-"))
                    : (memberReference.expr.type.allparams().isEmpty() ? "" : "-") + memberReference.expr.type.allparams().stream().map(this::getFqClassName).collect(Collectors.joining("-")));
        } else if (tree instanceof com.sun.tools.javac.tree.JCTree.JCMethodDecl) {
            var method = (com.sun.tools.javac.tree.JCTree.JCMethodDecl) tree;
            return method.sym.owner.flatName() + "." + normarizeMethodName(method.name.toString(), className)
                    + (method.type.getParameterTypes().isEmpty() ? "" : "-")
                    + method.type.getParameterTypes().stream().map(this::getFqClassName).collect(Collectors.joining("-"));
        }

        return "";
    }

    private String methodFqName(com.sun.tools.javac.code.Symbol.MethodSymbol method) {
        return method.owner.flatName() + "." + normarizeMethodName(method.name.toString(), method.owner.name.toString())
                + (method.type.getParameterTypes().isEmpty() ? "" : "-")
                + method.type.getParameterTypes().stream().map(this::getFqClassName).collect(Collectors.joining("-"));
    }

    private String getFqClassName(Type type) {
        if (type == null) {
            return "";
        }

        if (type.isPrimitive()) {
            return type.getTag().name();
        } else if (type.getTag() == TypeTag.ARRAY) {
            return type.toString();
        } else if (type instanceof Type.CapturedType) {
            return type.getUpperBound().tsym.flatName().toString();
        } else if (type.tsym != null) {
            return type.tsym.flatName().toString();
        }

        return "";
    }

    private String getClassName(Type type) {
        if (type == null) {
            return "";
        }

        if (type.getTag() == TypeTag.ARRAY) {
            return type.toString();
        } else {
            return type.tsym.name.toString();
        }
    }

    private String normarizeMethodName(String methodName, String className) {
        return methodName.equals("<init>") ? className : methodName;
    }
}
