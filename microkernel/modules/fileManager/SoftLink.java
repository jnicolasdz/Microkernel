package microkernel.modules.fileManager;

public class SoftLink extends Inode {

    private final String target;

    public SoftLink(int inodeId, int directBlocksAmount, String name, String target) {
        super(inodeId, directBlocksAmount, name);
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("El destino del enlace no puede estar vacío.");
        }
        this.target = target;
        this.setOwnerPermission(07);
        this.setGroupPermission(07);
        this.setOtherPermission(07);
        this.setType('l');
    }

    public String getTarget() {
        return target;
    }

    @Override
    public String toString() {
        return id + " " + type + permissionToString(ownerPermission)
            + permissionToString(groupPermission) + permissionToString(otherPermission)
            + " " + date + " " + name + " -> " + target;
    }
}
