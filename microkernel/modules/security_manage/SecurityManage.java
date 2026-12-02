package microkernel.modules.security_manage;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import microkernel.core.MicroKernel;
import microkernel.core.Module;
import microkernel.modules.fileManager.File;
import microkernel.modules.fileManager.FilesManage;
import microkernel.modules.fileManager.Inode;

/** Authentication, access-control, and audit module for the microkernel. */
public class SecurityManage extends Module<SecurityManage> {

    private static final int PASSWORD_ITERATIONS = 120_000;
    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, UserAccount> users = new HashMap<>();
    private final Map<String, String> activeSessions = new HashMap<>();
    private final Map<AclKey, Boolean> acl = new HashMap<>();
    private final Map<String, MemoryRegion> memoryRegions = new HashMap<>();
    private final List<AuditEvent> auditLog = new ArrayList<>();
    private boolean active = true;

    public SecurityManage(MicroKernel kernel, String username, String password) {
        super(kernel);
        if (kernel == null) {
            throw new IllegalArgumentException("El microkernel no puede ser nulo.");
        }
        this.bootstrapRoot(username, password.toCharArray());
    }

    /**
     * Creates the first administrator. This operation is available only before
     * any account has been created.
     */
    public synchronized boolean bootstrapRoot(String username, char[] password) {
        ensureActive();
        if (!users.isEmpty()) {
            audit("PRIVILEGE_ESCALATION_DENIED", username, "bootstrap", false,
                "La cuenta inicial ya fue creada.");
            return false;
        }
        String normalizedUsername = validateUsername(username);
        byte[] salt = newSalt();
        users.put(normalizedUsername,
            new UserAccount(Role.ROOT_ADMIN, salt, hashPassword(password, salt)));
        audit("ROOT_BOOTSTRAPPED", normalizedUsername, "account", true, "");
        return true;
    }

    public synchronized Session authenticate(String username, char[] password) {
        ensureActive();
        String normalizedUsername = username == null ? "" : username.trim();
        UserAccount account = users.get(normalizedUsername);
        if (account == null || password == null || password.length < 8
            || !MessageDigest.isEqual(account.passwordHash, hashPassword(password, account.salt))) {
            audit("AUTHENTICATION_FAILED", normalizedUsername, "login", false,
                "Credenciales inválidas.");
            return null;
        }

        String token = UUID.randomUUID().toString();
        activeSessions.put(token, normalizedUsername);
        audit("AUTHENTICATION_SUCCEEDED", normalizedUsername, "login", true, "");
        return new Session(normalizedUsername, token);
    }

    public synchronized boolean logout(Session session) {
        ensureActive();
        String username = session == null ? "unknown" : session.username;
        if (!isValidSession(session)) {
            audit("SESSION_INVALID", username, "logout", false, "Sesión inválida.");
            return false;
        }
        activeSessions.remove(session.token);
        audit("LOGOUT", username, "session", true, "");
        return true;
    }

    public synchronized boolean createUser(
        Session actor, String username, char[] password, Role role
    ) {
        ensureActive();
        if (!requireAdministrator(actor, "create-user")) {
            return false;
        }
        String normalizedUsername = validateUsername(username);
        validatePassword(password);
        if (role == null) {
            throw new IllegalArgumentException("El perfil del usuario no puede ser nulo.");
        }
        if (users.containsKey(normalizedUsername)) {
            audit("USER_CREATION_DENIED", actor.username, normalizedUsername, false,
                "El usuario ya existe.");
            return false;
        }

        byte[] salt = newSalt();
        users.put(normalizedUsername,
            new UserAccount(role, salt, hashPassword(password, salt)));
        audit("USER_CREATED", actor.username, normalizedUsername, true, role.name());
        return true;
    }

    public synchronized boolean setUserRole(Session actor, String username, Role role) {
        ensureActive();
        if (!requireAdministrator(actor, "change-user-role")) {
            return false;
        }
        String normalizedUsername = username == null ? "" : username.trim();
        UserAccount target = users.get(normalizedUsername);
        if (target == null || role == null) {
            audit("ROLE_CHANGE_DENIED", actor.username, normalizedUsername, false,
                "Usuario o perfil inválido.");
            return false;
        }
        if (target.role == Role.ROOT_ADMIN && role != Role.ROOT_ADMIN
            && countAdministrators() == 1) {
            audit("PRIVILEGE_ESCALATION_DENIED", actor.username, normalizedUsername,
                false, "No se puede degradar al último administrador.");
            return false;
        }
        target.role = role;
        audit("ROLE_CHANGED", actor.username, normalizedUsername, true, role.name());
        return true;
    }

    /** Adds or replaces a user-specific ACL entry for a process, memory region, or file path. */
    public synchronized boolean grantPermission(
        Session actor,
        String username,
        ResourceType resourceType,
        String resourceId,
        Permission permission
    ) {
        return setPermission(actor, username, resourceType, resourceId, permission, true);
    }

    /** Adds an explicit denial, which overrides the user's role defaults. */
    public synchronized boolean denyPermission(
        Session actor,
        String username,
        ResourceType resourceType,
        String resourceId,
        Permission permission
    ) {
        return setPermission(actor, username, resourceType, resourceId, permission, false);
    }

    /** Removes a user-specific ACL entry and restores the role default. */
    public synchronized boolean revokePermission(
        Session actor,
        String username,
        ResourceType resourceType,
        String resourceId,
        Permission permission
    ) {
        ensureActive();
        if (!requireAdministrator(actor, "revoke-permission")) {
            return false;
        }
        String normalizedUsername = username == null ? "" : username.trim();
        if (!users.containsKey(normalizedUsername)) {
            audit("ACL_UPDATE_DENIED", actor.username, normalizedUsername, false,
                "El usuario no existe.");
            return false;
        }
        String normalizedResource = resolveResourceId(resourceType, resourceId, permission);
        if (normalizedResource == null) {
            audit("ACL_UPDATE_DENIED", actor.username, resourceId, false,
                "El recurso no existe.");
            return false;
        }
        acl.remove(new AclKey(normalizedUsername, resourceType, normalizedResource, permission));
        audit("ACL_REVOKED", actor.username, normalizedResource, true,
            normalizedUsername + ":" + permission.name());
        return true;
    }

    public synchronized boolean authorizeProcessExecution(Session session, String processName) {
        ensureActive();
        String normalizedName = normalizeResourceName(processName, "El proceso");
        return authorize(session, ResourceType.PROCESS, normalizedName, Permission.EXECUTE);
    }

    /**
     * Registers an address range that can subsequently be checked by
     * {@link #authorizeMemoryAccess(Session, int, int, boolean)}.
     */
    public synchronized boolean registerMemoryRegion(
        Session actor, String regionId, int startAddress, int length
    ) {
        ensureActive();
        if (!requireAdministrator(actor, "register-memory-region")) {
            return false;
        }
        String normalizedId = normalizeResourceName(regionId, "La región");
        long endAddress = (long) startAddress + length;
        if (startAddress < 0 || length < 1 || endAddress > (long) Integer.MAX_VALUE + 1) {
            audit("MEMORY_VIOLATION", actor.username, normalizedId, false,
                "Rango de memoria inválido.");
            throw new IllegalArgumentException("El rango de memoria no es válido.");
        }
        if (memoryRegions.containsKey(normalizedId)) {
            throw new IllegalArgumentException("Ya existe la región de memoria: " + normalizedId);
        }
        for (MemoryRegion region : memoryRegions.values()) {
            if (startAddress < region.endAddress && endAddress > region.startAddress) {
                audit("MEMORY_VIOLATION", actor.username, normalizedId, false,
                    "El rango se superpone con otra región.");
                throw new IllegalArgumentException("Las regiones de memoria no pueden superponerse.");
            }
        }
        memoryRegions.put(normalizedId, new MemoryRegion(startAddress, endAddress));
        audit("MEMORY_REGION_REGISTERED", actor.username, normalizedId, true,
            startAddress + ":" + endAddress);
        return true;
    }

    public synchronized boolean authorizeMemoryAccess(
        Session session, int address, int length, boolean write
    ) {
        ensureActive();
        String username = session == null ? "unknown" : session.username;
        long endAddress = (long) address + length;
        if (address < 0 || length < 1 || endAddress > (long) Integer.MAX_VALUE + 1) {
            audit("MEMORY_VIOLATION", username, address + ":" + length, false,
                "Rango de memoria inválido.");
            return false;
        }

        Permission permission = write ? Permission.WRITE : Permission.READ;
        for (Map.Entry<String, MemoryRegion> entry : memoryRegions.entrySet()) {
            MemoryRegion region = entry.getValue();
            if (address >= region.startAddress && endAddress <= region.endAddress) {
                return authorize(session, ResourceType.MEMORY, entry.getKey(), permission);
            }
        }
        audit("MEMORY_VIOLATION", username, address + ":" + length, false,
            "El rango no pertenece a una región registrada.");
        return false;
    }

    public synchronized boolean authorizeFileAccess(Session session, String path, boolean write) {
        ensureActive();
        String fileResource = resolveFileResource(path);
        if (fileResource == null) {
            audit("UNAUTHORIZED_ACCESS", session == null ? "unknown" : session.username,
                path, false, "El archivo no existe o el módulo de archivos no está activo.");
            return false;
        }
        return authorize(session, ResourceType.FILE, fileResource,
            write ? Permission.WRITE : Permission.READ);
    }

    public synchronized void requireProcessExecution(Session session, String processName) {
        if (!authorizeProcessExecution(session, processName)) {
            throw new SecurityException("Permiso denegado para ejecutar el proceso.");
        }
    }

    public synchronized void requireMemoryAccess(
        Session session, int address, int length, boolean write
    ) {
        if (!authorizeMemoryAccess(session, address, length, write)) {
            throw new SecurityException("Permiso denegado para acceder a la memoria.");
        }
    }

    public synchronized void requireFileAccess(Session session, String path, boolean write) {
        if (!authorizeFileAccess(session, path, write)) {
            throw new SecurityException("Permiso denegado para acceder al archivo.");
        }
    }

    public synchronized Role getUserRole(Session session) {
        ensureActive();
        if (!isValidSession(session)) {
            return null;
        }
        return users.get(session.username).role;
    }

    public synchronized List<AuditEvent> getAuditLog() {
        return List.copyOf(auditLog);
    }

    private boolean setPermission(
        Session actor,
        String username,
        ResourceType resourceType,
        String resourceId,
        Permission permission,
        boolean allowed
    ) {
        ensureActive();
        if (!requireAdministrator(actor, allowed ? "grant-permission" : "deny-permission")) {
            return false;
        }
        String normalizedUsername = username == null ? "" : username.trim();
        if (!users.containsKey(normalizedUsername)) {
            audit("ACL_UPDATE_DENIED", actor.username, normalizedUsername, false,
                "El usuario no existe.");
            return false;
        }
        String normalizedResource = resolveResourceId(resourceType, resourceId, permission);
        if (normalizedResource == null) {
            audit("ACL_UPDATE_DENIED", actor.username, resourceId, false,
                "El recurso no existe.");
            return false;
        }
        acl.put(new AclKey(normalizedUsername, resourceType, normalizedResource, permission),
            allowed);
        audit(allowed ? "ACL_PERMISSION_GRANTED" : "ACL_PERMISSION_DENIED",
            actor.username, normalizedResource, true,
            normalizedUsername + ":" + permission.name());
        return true;
    }

    private boolean authorize(
        Session session, ResourceType resourceType, String resourceId, Permission permission
    ) {
        String username = session == null ? "unknown" : session.username;
        if (!isValidSession(session)) {
            audit("UNAUTHORIZED_ACCESS", username, resourceId, false, "Sesión inválida.");
            return false;
        }

        UserAccount account = users.get(session.username);
        boolean allowed;
        if (account.role == Role.ROOT_ADMIN) {
            allowed = true;
        } else {
            Boolean explicitPermission = acl.get(
                new AclKey(session.username, resourceType, resourceId, permission));
            allowed = explicitPermission != null
                ? explicitPermission
                : roleAllows(account.role, resourceType, permission);
        }
        if (!allowed) {
            audit("UNAUTHORIZED_ACCESS", username, resourceId, false,
                resourceType + ":" + permission);
        }
        return allowed;
    }

    private boolean roleAllows(Role role, ResourceType resourceType, Permission permission) {
        if (role == Role.ROOT_ADMIN) {
            return true;
        }
        if (resourceType == ResourceType.PROCESS) {
            return role == Role.STANDARD_USER && permission == Permission.EXECUTE;
        }
        if (resourceType == ResourceType.MEMORY) {
            return permission == Permission.READ || role == Role.STANDARD_USER;
        }
        return permission == Permission.READ || role == Role.STANDARD_USER;
    }

    private String resolveResourceId(
        ResourceType resourceType, String resourceId, Permission permission
    ) {
        if (resourceType == null || permission == null || !isPermissionValid(resourceType, permission)) {
            throw new IllegalArgumentException("El tipo de recurso o permiso no es válido.");
        }
        if (resourceType == ResourceType.FILE) {
            return resolveFileResource(resourceId);
        }
        String normalizedId = normalizeResourceName(resourceId, "El recurso");
        if (resourceType == ResourceType.MEMORY && !memoryRegions.containsKey(normalizedId)) {
            return null;
        }
        return normalizedId;
    }

    private boolean isPermissionValid(ResourceType resourceType, Permission permission) {
        return resourceType == ResourceType.PROCESS
            ? permission == Permission.EXECUTE
            : permission == Permission.READ || permission == Permission.WRITE;
    }

    private String resolveFileResource(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        FilesManage files = kernel.invoke_module(FilesManage.class);
        if (files == null) {
            return null;
        }
        try {
            Inode inode = files.inspect(path);
            if (inode instanceof File) {
                return "inode:" + inode.getId();
            }
            return null;
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException exception) {
            return null;
        }
    }

    private boolean requireAdministrator(Session actor, String operation) {
        if (isValidSession(actor) && users.get(actor.username).role == Role.ROOT_ADMIN) {
            return true;
        }
        audit("PRIVILEGE_ESCALATION_DENIED",
            actor == null ? "unknown" : actor.username, operation, false,
            "Se requiere una sesión de administrador.");
        return false;
    }

    private boolean isValidSession(Session session) {
        return session != null
            && session.username.equals(activeSessions.get(session.token))
            && users.containsKey(session.username);
    }

    private int countAdministrators() {
        int count = 0;
        for (UserAccount account : users.values()) {
            if (account.role == Role.ROOT_ADMIN) {
                count++;
            }
        }
        return count;
    }

    private String validateUsername(String username) {
        if (username == null || !username.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException(
                "El usuario debe tener entre 1 y 64 caracteres alfanuméricos, '.', '_' o '-'.");
        }
        return username;
    }

    private void validatePassword(char[] password) {
        if (password == null || password.length < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }
    }

    private String normalizeResourceName(String resourceId, String label) {
        if (resourceId == null || resourceId.isBlank() || resourceId.indexOf('\0') >= 0) {
            throw new IllegalArgumentException(label + " no puede estar vacía.");
        }
        return resourceId.trim();
    }

    private byte[] newSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        RANDOM.nextBytes(salt);
        return salt;
    }

    private byte[] hashPassword(char[] password, byte[] salt) {
        validatePassword(password);
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, PASSWORD_ITERATIONS, HASH_LENGTH);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(keySpec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo derivar la credencial.", exception);
        } finally {
            keySpec.clearPassword();
        }
    }

    private void audit(
        String action, String actor, String resource, boolean allowed, String details
    ) {
        auditLog.add(new AuditEvent(Instant.now(), action, actor, resource, allowed, details));
    }

    private void ensureActive() {
        if (!active) {
            throw new IllegalStateException("El módulo de seguridad ya fue detenido.");
        }
    }

    @Override
    protected String verbose() {
        return "SecurityManage: " + users.size() + " usuarios, "
            + activeSessions.size() + " sesiones activas, "
            + auditLog.size() + " eventos de auditoría.";
    }

    @Override
    protected void init() {
        ensureActive();
    }

    @Override
    protected synchronized void exit() {
        for (UserAccount account : users.values()) {
            Arrays.fill(account.salt, (byte) 0);
            Arrays.fill(account.passwordHash, (byte) 0);
        }
        users.clear();
        activeSessions.clear();
        acl.clear();
        memoryRegions.clear();
        active = false;
    }
}
