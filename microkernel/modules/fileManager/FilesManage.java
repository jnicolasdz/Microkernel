package microkernel.modules.fileManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

import microkernel.core.MicroKernel;
import microkernel.core.Module;

public class FilesManage extends Module<FilesManage> {

    private static final int MAX_LINK_DEPTH = 40;
    private final int blockSize;
    private final boolean[] allocatedBlocks;
    private final Inode[] inodeTable;
    private final int directBlocksAmount;
    private final int indirectBlocksAmount;
    private Folder root;

    public FilesManage(
        MicroKernel kernel,
        int inodeAmount,
        int blockAmount,
        int blockSize,
        int directBlocksAmount
    ) {
        super(kernel);
        if (kernel == null) {
            throw new IllegalArgumentException("El microkernel no puede ser nulo.");
        }
        if (inodeAmount < 1 || blockAmount < 1 || blockSize < 1) {
            throw new IllegalArgumentException("Inodos, bloques y tamaño de bloque deben ser positivos.");
        }
        if (directBlocksAmount < 0) {
            throw new IllegalArgumentException("La cantidad de bloques directos no puede ser negativa.");
        }

        this.blockSize = blockSize;
        this.allocatedBlocks = new boolean[blockAmount];
        this.inodeTable = new Inode[inodeAmount];
        this.directBlocksAmount = directBlocksAmount;
        this.indirectBlocksAmount = blockSize / Integer.BYTES;
        this.root = new Folder(0, directBlocksAmount, "/");
        this.inodeTable[0] = root;
    }

    public Folder getRoot() {
        ensureActive();
        return root;
    }

    public File createFile(String path, int sizeInBytes) {
        if (sizeInBytes < 0) {
            throw new IllegalArgumentException("El tamaño del archivo no puede ser negativo.");
        }
        ParentAndName destination = resolveDestination(path);
        ensureNameAvailable(destination.parent, destination.name);
        int dataBlockCount = (int) (((long) sizeInBytes + blockSize - 1) / blockSize);
        int maximumDataBlocks = directBlocksAmount + indirectBlocksAmount;
        if (dataBlockCount > maximumDataBlocks) {
            throw new IllegalStateException(
                "EFBIG: El archivo excede la capacidad de sus bloques directos e indirectos."
            );
        }
        int indirectBlockCount = dataBlockCount > directBlocksAmount ? 1 : 0;
        int requiredBlocks = dataBlockCount + indirectBlockCount;
        if (getFreeBlockCount() < requiredBlocks) {
            throw new IllegalStateException("ENOSPC: No hay bloques libres.");
        }

        int inodeId = findFreeInode();
        File file = new File(inodeId, directBlocksAmount, destination.name, sizeInBytes);
        int[] indirectDataBlocks = new int[Math.max(0, dataBlockCount - directBlocksAmount)];
        for (int i = 0; i < dataBlockCount; i++) {
            int block = allocateBlock();
            if (i < directBlocksAmount) {
                file.directBlocks[i] = block;
            } else {
                indirectDataBlocks[i - directBlocksAmount] = block;
            }
        }
        if (indirectBlockCount > 0) {
            file.setIndirectBlock(allocateBlock());
            file.setIndirectDataBlocks(indirectDataBlocks);
        }
        inodeTable[inodeId] = file;
        destination.parent.addContainer(file);
        return file;
    }

    public Folder createFolder(String path) {
        ParentAndName destination = resolveDestination(path);
        ensureNameAvailable(destination.parent, destination.name);
        int inodeId = findFreeInode();
        Folder folder = new Folder(inodeId, directBlocksAmount, destination.name);
        inodeTable[inodeId] = folder;
        destination.parent.addContainer(folder);
        return folder;
    }

    public SoftLink createSoftLink(String path, String target) {
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("El destino del enlace no puede estar vacío.");
        }
        ParentAndName destination = resolveDestination(path);
        ensureNameAvailable(destination.parent, destination.name);
        int inodeId = findFreeInode();
        SoftLink link = new SoftLink(inodeId, directBlocksAmount, destination.name, target);
        inodeTable[inodeId] = link;
        destination.parent.addContainer(link);
        return link;
    }

    public HardLink createHardLink(String path, String targetPath) {
        Inode target = resolvePath(targetPath, true, 0);
        if (!(target instanceof File file)) {
            throw new IllegalStateException("Solo se pueden crear hard links a archivos.");
        }

        ParentAndName destination = resolveDestination(path);
        ensureNameAvailable(destination.parent, destination.name);
        HardLink link = new HardLink(destination.name, file);
        file.addLink();
        destination.parent.addContainer(link);
        return link;
    }

    public String readFile(String path) {
        Inode inode = resolvePath(path, true, 0);
        if (!(inode instanceof File file)) {
            throw new IllegalStateException("La ruta no es un archivo: " + path);
        }
        return "Lectura simulada: " + path + " (" + file.getSize() + " bytes).";
    }

    public String listFolder(String path) {
        Inode inode = resolvePath(path, true, 0);
        if (!(inode instanceof Folder folder)) {
            throw new IllegalStateException("La ruta no es una carpeta: " + path);
        }
        return folder.getContainersList();
    }

    public Inode inspect(String path) {
        return resolvePath(path, true, 0);
    }

    public void delete(String path) {
        ParentAndName destination = resolveDestination(path);
        Inode inode = findChild(destination.parent, destination.name);
        if (inode == null) {
            throw new NoSuchElementException("No existe la ruta: " + path);
        }
        if (inode instanceof Folder folder && !folder.getContainers().isEmpty()) {
            throw new IllegalStateException("La carpeta no está vacía: " + path);
        }
        File linkedFile = null;
        if (inode instanceof File file) {
            linkedFile = file;
        } else if (inode instanceof HardLink hardLink) {
            linkedFile = hardLink.getTarget();
        }
        if (linkedFile != null) {
            if (linkedFile.removeLink() == 0) {
                releaseFileBlocks(linkedFile);
                inodeTable[linkedFile.id] = null;
            }
        } else {
            inodeTable[inode.id] = null;
        }
        destination.parent.removeContainer(inode);
    }

    public int getFreeInodeCount() {
        int free = 0;
        for (Inode inode : inodeTable) {
            if (inode == null) {
                free++;
            }
        }
        return free;
    }

    public int getFreeBlockCount() {
        int free = 0;
        for (boolean allocated : allocatedBlocks) {
            if (!allocated) {
                free++;
            }
        }
        return free;
    }

    public int getBlockSize() {
        return blockSize;
    }

    private ParentAndName resolveDestination(String path) {
        List<String> parts = normalizePath(path);
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("La raíz no puede ser un destino de creación o eliminación.");
        }
        String name = parts.get(parts.size() - 1);
        String parentPath = parts.size() == 1
            ? "/"
            : "/" + String.join("/", parts.subList(0, parts.size() - 1));
        Inode parent = resolvePath(parentPath, true, 0);
        if (!(parent instanceof Folder folder)) {
            throw new IllegalStateException("El directorio padre no es una carpeta: " + parentPath);
        }
        return new ParentAndName(folder, name);
    }

    private Inode resolvePath(String path, boolean followFinalLink, int depth) {
        ensureActive();
        if (depth > MAX_LINK_DEPTH) {
            throw new IllegalStateException("ELOOP: Se excedió el límite de resolución de enlaces simbólicos.");
        }
        List<String> parts = normalizePath(path);
        Folder current = root;
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            Inode child = findChild(current, part);
            if (child == null) {
                throw new NoSuchElementException("No existe la ruta: " + path);
            }
            if (child instanceof HardLink hardLink) {
                child = hardLink.getTarget();
            }
            boolean finalPart = i == parts.size() - 1;
            if (child instanceof SoftLink link && (!finalPart || followFinalLink)) {
                String parentPath = i == 0 ? "/" : "/" + String.join("/", parts.subList(0, i));
                String targetPath = link.getTarget().startsWith("/")
                    ? link.getTarget()
                    : parentPath.equals("/")
                        ? "/" + link.getTarget()
                        : parentPath + "/" + link.getTarget();
                if (!finalPart) {
                    targetPath += "/" + String.join("/", parts.subList(i + 1, parts.size()));
                }
                return resolvePath(targetPath, followFinalLink, depth + 1);
            }
            if (!finalPart) {
                if (!(child instanceof Folder folder)) {
                    throw new IllegalStateException("Un componente de la ruta no es una carpeta: " + part);
                }
                current = folder;
            } else {
                return child;
            }
        }
        return root;
    }

    private List<String> normalizePath(String path) {
        ensureActive();
        if (path == null || path.isBlank() || path.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("La ruta no puede estar vacía ni contener NUL.");
        }
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(part);
            }
        }
        return parts;
    }

    private Inode findChild(Folder folder, String name) {
        for (Inode child : folder.getContainers()) {
            if (child.getName().equals(name)) {
                return child;
            }
        }
        return null;
    }

    private void ensureNameAvailable(Folder parent, String name) {
        if (findChild(parent, name) != null) {
            throw new IllegalStateException("EEXIST: Ya existe una entrada con el nombre " + name + ".");
        }
    }

    private int findFreeInode() {
        for (int i = 0; i < inodeTable.length; i++) {
            if (inodeTable[i] == null) {
                return i;
            }
        }
        throw new IllegalStateException("ENOSPC: No hay inodos libres.");
    }

    private int allocateBlock() {
        for (int i = 0; i < allocatedBlocks.length; i++) {
            if (!allocatedBlocks[i]) {
                allocatedBlocks[i] = true;
                return i;
            }
        }
        throw new IllegalStateException("ENOSPC: No hay bloques libres.");
    }

    private void releaseBlock(int block) {
        if (block < 0 || block >= allocatedBlocks.length || !allocatedBlocks[block]) {
            throw new IllegalStateException("Referencia a bloque inválida: " + block);
        }
        allocatedBlocks[block] = false;
    }

    private void releaseFileBlocks(File file) {
        for (int block : file.directBlocks) {
            if (block >= 0) {
                releaseBlock(block);
            }
        }
        for (int block : file.indirectDataBlocks) {
            releaseBlock(block);
        }
        if (file.indirectBlock >= 0) {
            releaseBlock(file.indirectBlock);
        }
        file.clearBlockReferences();
    }

    private void ensureActive() {
        if (root == null) {
            throw new IllegalStateException("El módulo de archivos ya fue detenido.");
        }
    }

    @Override
    protected String verbose() {
        return "FilesManage: " + getFreeInodeCount() + " inodos y "
            + getFreeBlockCount() + " bloques libres.";
    }

    @Override
    protected void init() {
        ensureActive();
    }

    @Override
    protected void exit() {
        Arrays.fill(inodeTable, null);
        Arrays.fill(allocatedBlocks, false);
        root = null;
    }
}
