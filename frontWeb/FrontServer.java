package frontweb;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import microkernel.core.MicroKernel;
import microkernel.modules.IOManage.DiskConfiguration;
import microkernel.modules.IOManage.DiskSchedulingAlgorithm;
import microkernel.modules.IOManage.DiskType;
import microkernel.modules.IOManage.HeadDirection;
import microkernel.modules.IOManage.IOManage;
import microkernel.modules.IOManage.SimulatedDisk;
import microkernel.modules.fileManager.File;
import microkernel.modules.fileManager.FilesManage;
import microkernel.modules.fileManager.Folder;
import microkernel.modules.fileManager.Inode;
import microkernel.modules.memory_manage.MemoryManage;
import microkernel.modules.process_manage.Process;
import microkernel.modules.process_manage.ProcessManage;
import microkernel.modules.process_manage.ScheduleResult;
import microkernel.modules.security_manage.AuditEvent;
import microkernel.modules.security_manage.SecurityManage;
import microkernel.modules.security_manage.Session;

public final class FrontServer {
    private static final int PORT = 8081;
    private static MicroKernel kernel;
    private static FilesManage files;
    private static MemoryManage memory;
    private static ProcessManage processes;
    private static IOManage io;
    private static SecurityManage security;
    private static Session session;

    public static void main(String[] args) throws Exception {
        kernel = new MicroKernel();
        files = new FilesManage(kernel, 128, 1024, 8, 8);
        memory = new MemoryManage(kernel, 1024, MemoryManage.DYNAMIC, MemoryManage.FIRST_FIT);
        processes = new ProcessManage(kernel, "round-robin", 3);
        io = new IOManage(kernel);
        security = new SecurityManage(kernel, "root", "12345678");
        kernel.load_modules(files, memory, processes, io, security);
        kernel.boot();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", FrontServer::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        System.out.println("MicroKernel Front: http://localhost:" + PORT);
    }

    private static void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (path.startsWith("/api/")) {
                routeApi(exchange, path);
                return;
            }
            serveStatic(exchange, path);
        } catch (Exception exception) {
            send(exchange, 400, "{\"error\":" + quote(exception.getMessage()) + "}");
        }
    }

    private static void routeApi(HttpExchange exchange, String path) throws IOException {
        Map<String, Object> body = exchange.getRequestMethod().equals("POST")
            ? parseJson(readBody(exchange)) : Map.of();
        switch (path) {
            case "/api/state" -> send(exchange, 200, stateJson());
            case "/api/process/tick" -> {
                ScheduleResult result = processes.tick();
                if (result != null && "terminated".equals(result.getResult())) {
                    memory.free(result.getProcess());
                }
                send(exchange, 200, "{\"ok\":true}");
            }
            case "/api/process/create" -> {
                String name = text(body, "name", "Proceso");
                Process process = processes.createProcess(name, number(body, "priority", 0),
                    number(body, "burst", 5), number(body, "memory", 64));
                boolean allocated = memory.allocate(process);
                if (!allocated) process.setState("blocked");
                send(exchange, 200, "{\"ok\":true,\"pid\":" + process.getId() + "}");
            }
            case "/api/process/strategy" -> {
                processes.setStrategy(text(body, "strategy", "round-robin"), number(body, "quantum", 3));
                send(exchange, 200, "{\"ok\":true}");
            }
            case "/api/memory/configure" -> {
                String scheme = text(body, "scheme", MemoryManage.DYNAMIC);
                String strategy = text(body, "strategy", MemoryManage.FIRST_FIT);
                memory.configure(scheme, strategy);
                if (MemoryManage.FIXED.equals(scheme)) {
                    List<Integer> partitionValues = integerList(body.get("partitions"));
                    int[] partitions = partitionValues.stream().mapToInt(Integer::intValue).toArray();
                    memory.configureFixedPartitions(partitions);
                }
                send(exchange, 200, "{\"ok\":true}");
            }
            case "/api/memory/compact" -> { memory.compact(); send(exchange, 200, "{\"ok\":true}"); }
            case "/api/files/create" -> {
                String filePath = text(body, "path", "/nuevo");
                if ("folder".equals(text(body, "type", "file"))) files.createFolder(filePath);
                else files.createFile(filePath, number(body, "size", 0));
                send(exchange, 200, "{\"ok\":true}");
            }
            case "/api/io/schedule" -> {
                String name = text(body, "name", "DISCO-0");
                SimulatedDisk disk;
                try { disk = io.getDisk(name); }
                catch (Exception exception) {
                    DiskConfiguration config = new DiskConfiguration(DiskType.MAGNETIC, 32, 8, 200, 7200);
                    disk = io.createDisk(name, config, number(body, "head", 50));
                }
                List<Integer> requests = integerList(body.get("requests"));
                DiskSchedulingAlgorithm algorithm = DiskSchedulingAlgorithm.valueOf(text(body, "algorithm", "FCFS"));
                List<Integer> order = disk.scheduleRequests(requests, algorithm, HeadDirection.UP);
                send(exchange, 200, "{\"order\":" + integerArray(order) + "}");
            }
            case "/api/login" -> {
                session = security.authenticate(text(body, "username", ""), text(body, "password", "").toCharArray());
                if (session == null) throw new SecurityException("Credenciales inválidas");
                send(exchange, 200, "{\"ok\":true,\"role\":" + quote(security.getUserRole(session).name()) + "}");
            }
            default -> send(exchange, 404, "{\"error\":\"Ruta no encontrada\"}");
        }
    }

    private static String stateJson() {
        StringBuilder json = new StringBuilder("{");
        json.append("\"processes\":[");
        boolean first = true;
        for (Process process : processes.getProcesses().values()) {
            if (!first) json.append(','); first = false;
            json.append('{').append("\"id\":").append(process.getId())
                .append(",\"name\":").append(quote(process.getName()))
                .append(",\"state\":").append(quote(process.getState()))
                .append(",\"priority\":").append(process.getPriority())
                .append(",\"burst\":").append(process.getBurst())
                .append(",\"remaining\":").append(process.getRemainingBurst())
                .append(",\"cpuUsed\":").append(process.getCpuUsed())
                .append(",\"memoryNeed\":").append(process.getMemoryNeed()).append('}');
        }
        json.append("],\"processTick\":").append(processes.getTickCount())
            .append(",\"processStrategy\":").append(quote(processes.getStrategy()))
            .append(",\"processQuantum\":").append(processes.getQuantum())
            .append(",\"memory\":{").append("\"scheme\":").append(quote(memory.getScheme()))
            .append(",\"strategy\":").append(quote(memory.getStrategy()))
            .append(",\"total\":").append(memory.getTotalMemory())
            .append(",\"free\":").append(memory.getFreeMemory())
            .append(",\"allocated\":").append(memory.getAllocatedMemory())
            .append(",\"external\":").append(memory.getExternalFragmentation())
            .append(",\"map\":[");
        first = true;
        for (microkernel.modules.memory_manage.MemoryBlock block : memory.getMemoryMap()) {
            if (!first) json.append(','); first = false;
            json.append('{').append("\"start\":").append(block.getStart()).append(",\"size\":").append(block.getSize())
                .append(",\"ownerPid\":").append(block.getOwnerPid() == null ? "null" : block.getOwnerPid()).append('}');
        }
        json.append("]},\"files\":{").append("\"freeBlocks\":").append(files.getFreeBlockCount())
            .append(",\"freeInodes\":").append(files.getFreeInodeCount()).append(",\"items\":[");
        first = true;
        appendFileItems(json, files.getRoot(), "/", new boolean[]{true}, 0, null);
        json.append("]},\"io\":{").append("\"disks\":").append(io.getDisks().size())
            .append(",\"devices\":0")
            .append("},\"audit\":[");
        first = true;
        for (AuditEvent event : security.getAuditLog()) {
            if (!first) json.append(','); first = false;
            json.append('{').append("\"time\":").append(quote(event.getTimestamp().toString().substring(11, 19)))
                .append(",\"action\":").append(quote(event.getAction()))
                .append(",\"resource\":").append(quote(event.getResource()))
                .append(",\"allowed\":").append(event.isAllowed()).append('}');
        }
        json.append("]}");
        return json.toString();
    }

    private static void appendFileItems(StringBuilder json, Folder folder, String path, boolean[] first,
                                        int depth, String parentPath) {
        for (Inode child : folder.getContainers()) {
            if (!first[0]) json.append(',');
            first[0] = false;
            if (child instanceof File file) {
                json.append('{').append("\"path\":").append(quote(path + file.getName()))
                    .append(",\"type\":").append(quote("file"))
                    .append(",\"size\":").append(file.getSize())
                    .append(",\"depth\":").append(depth)
                    .append(",\"parent\":").append(parentPath == null ? "null" : quote(parentPath)).append('}');
            } else if (child instanceof Folder childFolder) {
                String folderPath = path + childFolder.getName();
                json.append('{').append("\"path\":").append(quote(folderPath + "/"))
                    .append(",\"type\":").append(quote("folder"))
                    .append(",\"size\":").append(0)
                    .append(",\"depth\":").append(depth)
                    .append(",\"parent\":").append(parentPath == null ? "null" : quote(parentPath)).append('}');
                appendFileItems(json, childFolder, folderPath + "/", first, depth + 1, folderPath);
            }
        }
    }

    private static void serveStatic(HttpExchange exchange, String requestPath) throws IOException {
        String relative = requestPath.equals("/") ? "index.html" : requestPath.substring(1);
        Path base = Path.of("frontWeb").toAbsolutePath();
        Path file = base.resolve(relative).normalize();
        if (!file.startsWith(base) || !Files.isRegularFile(file)) { send(exchange, 404, "Not found"); return; }
        byte[] bytes = Files.readAllBytes(file);
        String type = relative.endsWith(".css") ? "text/css" : relative.endsWith(".js") ? "text/javascript" : "text/html";
        exchange.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static Map<String, Object> parseJson(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        Matcher matcher = Pattern.compile("\\\"([^\\\"]+)\\\"\\s*:\\s*(\\\"(?:\\\\.|[^\\\"])*\\\"|[\\-0\\-9.]+|true|false|null|\\[[^\\]]*\\])").matcher(json);
        while (matcher.find()) result.put(matcher.group(1), decode(matcher.group(2)));
        return result;
    }

    private static Object decode(String value) {
        value = value.trim();
        if (value.startsWith("\"")) return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        if (value.startsWith("[")) {
            List<Object> list = new ArrayList<>();
            for (String item : value.substring(1, value.length() - 1).split(",")) { if (!item.trim().isEmpty()) list.add(Integer.parseInt(item.trim())); }
            return list;
        }
        if (value.matches("-?[0-9]+")) return Integer.parseInt(value);
        return value;
    }

    private static String text(Map<String, Object> body, String key, String fallback) {
        Object value = body.get(key); return value == null ? fallback : value.toString();
    }
    private static int number(Map<String, Object> body, String key, int fallback) {
        Object value = body.get(key); return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
    @SuppressWarnings("unchecked")
    private static List<Integer> integerList(Object value) {
        if (value instanceof List<?> list) { List<Integer> result = new ArrayList<>(); for (Object item : list) result.add(((Number) item).intValue()); return result; }
        return List.of();
    }
    private static String integerArray(List<Integer> values) {
        return values.toString().replaceAll(" ", "");
    }
    private static String quote(Object value) {
        return "\"" + String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }
}
