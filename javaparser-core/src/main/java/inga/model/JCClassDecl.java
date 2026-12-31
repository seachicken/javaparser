package inga.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class JCClassDecl extends JCTree {
    private String name;
    private String fqName;
    private List<String> interfaces;

    public JCClassDecl(String type, int pos, int startPos, int endPos, List<JCTree> children,
                       String name, List<String> interfaces) {
        this(type, pos, startPos, endPos, children, name, interfaces, "");
    }

    public JCClassDecl(String type, int pos, int startPos, int endPos, List<JCTree> children,
                       String name, List<String> interfaces, String fqName) {
        super(type, pos, startPos, endPos, children);
        this.name = name;
        this.interfaces = interfaces;
        this.fqName = fqName;
    }
}
