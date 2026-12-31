package net.nostalgica.reveritas.memory;

import java.util.AbstractList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodNode;

public final class PackedMethods extends AbstractList<MethodNode> {
    private final int flags;
    private byte[] bytes;
    private List<MethodNode> methods;

    private PackedMethods(byte[] bytes, int flags) {
        this.bytes = bytes;
        this.flags = flags;
    }

    public static PackedMethods pack(ClassNode node) {
        int flags = 0;
        for (MethodNode method : node.methods) {
            if (method.getClass() != MethodNode.class) return null;
            for (AbstractInsnNode at = method.instructions.getFirst(); at != null; at = at.getNext()) {
                if (at instanceof FrameNode && ((FrameNode) at).type == Opcodes.F_NEW) flags = ClassReader.EXPAND_FRAMES;
            }
        }
        ClassNode shell = new ClassNode();
        shell.visit(node.version, node.access, node.name, null, node.superName, null);
        shell.methods = node.methods;
        try {
            ClassWriter writer = new ClassWriter(0);
            shell.accept(writer);
            return new PackedMethods(writer.toByteArray(), flags);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private synchronized List<MethodNode> open() {
        if (this.methods == null) {
            ClassNode node = new ClassNode();
            new ClassReader(this.bytes).accept(node, this.flags);
            this.methods = node.methods;
            this.bytes = null;
        }
        return this.methods;
    }

    @Override
    public MethodNode get(int index) {
        return open().get(index);
    }

    @Override
    public int size() {
        return open().size();
    }

    @Override
    public MethodNode set(int index, MethodNode method) {
        return open().set(index, method);
    }

    @Override
    public void add(int index, MethodNode method) {
        open().add(index, method);
    }

    @Override
    public MethodNode remove(int index) {
        return open().remove(index);
    }
}
