package microkernel.modules.security_manage;

public class AclKey {
        public final String username;
        public final ResourceType resourceType;
        public final String resourceId;
        public final Permission permission;

        public AclKey(
            String username, ResourceType resourceType, String resourceId, Permission permission
        ) {
            this.username = username;
            this.resourceType = resourceType;
            this.resourceId = resourceId;
            this.permission = permission;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof AclKey key)) {
                return false;
            }
            return username.equals(key.username) && resourceType == key.resourceType
                && resourceId.equals(key.resourceId) && permission == key.permission;
        }

        @Override
        public int hashCode() {
            int result = username.hashCode();
            result = 31 * result + resourceType.hashCode();
            result = 31 * result + resourceId.hashCode();
            return 31 * result + permission.hashCode();
        }
    }
