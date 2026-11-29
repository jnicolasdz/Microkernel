package microkernel.modules.fileManager;

import java.util.ArrayList;

public class Folder extends Inode {

    private final ArrayList<Inode> containers = new ArrayList<>();

    public Folder(int inodeId, int directBlocksAmount, String name) {
        super(inodeId, directBlocksAmount, name);
        this.setOwnerPermission(07);
        this.setGroupPermission(05);
        this.setOtherPermission(05);
        this.setType('d');
    }

    public void addContainer(Inode container) {
        containers.add(container);
    }

    public void removeContainer(Inode container) {
        containers.remove(container);
    }

    public String getContainersList() {
        StringBuilder sb = new StringBuilder();
        for (Inode container : containers) {
            sb.append(container.toString()).append("\n");
        }
        return sb.toString();
    }

    public ArrayList<Inode> getContainers() {
        return new ArrayList<>(containers);
    }

    @Override
    public String toString() {
        return id + " " + type + permissionToString(ownerPermission)
            + permissionToString(groupPermission) + permissionToString(otherPermission)
            + " " + date + " " + name;
    }

}
