package microkernel.modules.security_manage;

public class UserAccount {
        public Role role;
        public  final byte[] salt;
        public final byte[] passwordHash;

        public UserAccount(Role role, byte[] salt, byte[] passwordHash) {
            this.role = role;
            this.salt = salt;
            this.passwordHash = passwordHash;
        }
    }
