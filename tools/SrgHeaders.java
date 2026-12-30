import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;

// Generate signatures for javac. The result is not executable and stays in build/.
public final class SrgHeaders {
    static Remapper mapping(Path path) throws IOException {
        Map<String,String> table=new HashMap<>();
        for (String line : Files.readAllLines(path)) {
            String[] f=line.split(" ");
            switch (f[0]) {
                case "CL:": table.put(f[1],f[2]); break;
                case "FD:": case "MD:":
                    boolean method=f[0].equals("MD:");
                    int boundary=f[1].lastIndexOf('/');
                    String member=f[1].substring(0,boundary)+"."+f[1].substring(boundary+1);
                    String dst=f[method ? 3 : 2];
                    table.put(member+(method ? f[2] : ""),dst.substring(dst.lastIndexOf('/')+1));
                    break;
                default: break;
            }
        }
        return new SimpleRemapper(table);
    }

    public static void main(String[] args) throws IOException {
        Remapper names=mapping(Paths.get(args[0]));
        Set<String> emitted=new HashSet<>();
        try (JarOutputStream out=new JarOutputStream(Files.newOutputStream(Paths.get(args[1])))) {
            for (int i=2;i<args.length;i++) {
                try (JarFile library=new JarFile(args[i])) {
                    for (JarEntry entry:Collections.list(library.entries())) {
                        if (!entry.getName().endsWith(".class")) continue;
                        try (InputStream stream=library.getInputStream(entry)) {
                            ClassReader in=new ClassReader(stream);
                            String file=names.mapType(in.getClassName())+".class";
                            if (!emitted.add(file)) continue;
                            ClassWriter headers=new ClassWriter(0);
                            in.accept(new ClassRemapper(headers,names),
                                ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                            out.putNextEntry(new JarEntry(file));
                            out.write(headers.toByteArray());
                            out.closeEntry();
                        }
                    }
                }
            }
        }
    }
}
