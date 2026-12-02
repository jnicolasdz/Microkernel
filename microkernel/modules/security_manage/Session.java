package microkernel.modules.security_manage;

public class Session {
        public final String username;
        public final String token;

        public Session(String username, String token) {
            this.username = username;
            this.token = token;
        }

        public String getUsername() {
            return username;
        }
    }
