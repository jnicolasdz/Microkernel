package microkernel.modules.fileManager;

import java.util.Arrays;

public class Inode {

    protected int ownerPermission;
    protected int groupPermission;
    protected int otherPermission;
    protected String date;
    protected char type;
    protected final int id;
    protected final int[] directBlocks;
    protected int indirectBlock = -1;
    protected int[] indirectDataBlocks = new int[0];
    protected final String name;

    protected Inode(int inodeId, int directBlocksAmount, String name) {
        if (directBlocksAmount < 0) {
            throw new IllegalArgumentException("La cantidad de bloques directos no puede ser negativa.");
        }
        this.id = inodeId;
        this.name = name;
        this.directBlocks = new int[directBlocksAmount];
        Arrays.fill(directBlocks, -1);
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int[] getDirectBlocks() {
        return directBlocks.clone();
    }

    public int getIndirectBlock() {
        return indirectBlock;
    }

    public int[] getIndirectDataBlocks() {
        return indirectDataBlocks.clone();
    }

    public char getType() {
        return type;
    }

    public void setType(char type) {
        this.type = type;
    }

    public String getDate() {
        return date;
    }
    public void setDate(String date) {
        this.date = date;
    }
    public int getOwnerPermission() {
        return ownerPermission;
    }
    public void setOwnerPermission(int ownerPermission) {
        this.ownerPermission = ownerPermission;
    }
    public int getGroupPermission() {
        return groupPermission;
    }
    public void setGroupPermission(int groupPermission) {
        this.groupPermission = groupPermission;
    }
    public int getOtherPermission() {
        return otherPermission;
    }

    public void setOtherPermission(int otherPermission) {
        this.otherPermission = otherPermission;
    }

    void setIndirectBlock(int indirectBlock) {
        this.indirectBlock = indirectBlock;
    }

    void setIndirectDataBlocks(int[] blocks) {
        this.indirectDataBlocks = blocks.clone();
    }

    void clearBlockReferences() {
        Arrays.fill(directBlocks, -1);
        indirectBlock = -1;
        indirectDataBlocks = new int[0];
    }

    protected String permissionToString(int octal) {
        char r = (octal & 4) != 0 ? 'r' : '-';
        char w = (octal & 2) != 0 ? 'w' : '-';
        char x = (octal & 1) != 0 ? 'x' : '-';
        return "" + r + w + x;
    }

}
