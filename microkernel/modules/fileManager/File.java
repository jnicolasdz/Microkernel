package microkernel.modules.fileManager;

public class File extends Inode {

    private final int size;
    private int linkCount = 1;

    public File(int inodeId, int directBlocksAmount, String name) {
        this(inodeId, directBlocksAmount, name, 0);
    }

    public File(int inodeId, int directBlocksAmount, String name, int size) {
        super(inodeId, directBlocksAmount, name);
        if (size < 0) {
            throw new IllegalArgumentException("El tamaño del archivo no puede ser negativo.");
        }
        this.size = size;
        this.setOwnerPermission(06);
        this.setGroupPermission(06);
        this.setOtherPermission(04);
        this.setType('-');
    }

    public int getSize() {
        return size;
    }

    public int getLinkCount() {
        return linkCount;
    }

    void addLink() {
        if (linkCount == 0) {
            throw new IllegalStateException("No se puede enlazar un archivo sin enlaces activos.");
        }
        linkCount++;
    }

    int removeLink() {
        if (linkCount == 0) {
            throw new IllegalStateException("El archivo ya no tiene enlaces activos.");
        }
        return --linkCount;
    }

    @Override
    public String toString() {
        return id + " " + type + permissionToString(ownerPermission)
            + permissionToString(groupPermission) + permissionToString(otherPermission)
            + " " + size + " " + linkCount + " " + date + " " + name;
    }
}