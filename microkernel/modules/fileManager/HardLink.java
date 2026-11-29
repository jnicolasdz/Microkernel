package microkernel.modules.fileManager;

public class HardLink extends Inode {

    private final File target;

    HardLink(String name, File target) {
        super(target.getId(), 0, name);
        this.target = target;
        this.setOwnerPermission(target.getOwnerPermission());
        this.setGroupPermission(target.getGroupPermission());
        this.setOtherPermission(target.getOtherPermission());
        this.setDate(target.getDate());
        this.setType('h');
    }

    public File getTarget() {
        return target;
    }

    @Override
    public String toString() {
        return id + " " + type + permissionToString(ownerPermission)
            + permissionToString(groupPermission) + permissionToString(otherPermission)
            + " " + target.getSize() + " " + date + " " + name
            + " => " + target.getName();
    }
}
