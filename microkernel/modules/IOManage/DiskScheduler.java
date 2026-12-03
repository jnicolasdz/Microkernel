package microkernel.modules.IOManage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class DiskScheduler {

    public List<Integer> schedule(
        int currentCylinder,
        List<Integer> requests,
        int cylinderCount,
        DiskSchedulingAlgorithm algorithm,
        HeadDirection direction
    ) {
        validate(currentCylinder, requests, cylinderCount, algorithm, direction);
        List<Integer> pending = new ArrayList<>(requests);
        switch (algorithm) {
            case FCFS:
                return pending;
            case SSTF:
                return shortestSeekFirst(currentCylinder, pending);
            case SCAN:
                return scan(currentCylinder, pending, direction, false);
            case C_SCAN:
                return scan(currentCylinder, pending, direction, true);
            default:
                throw new IllegalArgumentException("Algoritmo de planificación no soportado.");
        }
    }

    private List<Integer> shortestSeekFirst(int head, List<Integer> pending) {
        List<Integer> result = new ArrayList<>(pending.size());
        while (!pending.isEmpty()) {
            int closestIndex = 0;
            int closestDistance = Math.abs(pending.get(0) - head);
            for (int i = 1; i < pending.size(); i++) {
                int distance = Math.abs(pending.get(i) - head);
                if (distance < closestDistance) {
                    closestIndex = i;
                    closestDistance = distance;
                }
            }
            head = pending.remove(closestIndex);
            result.add(head);
        }
        return result;
    }

    private List<Integer> scan(
        int head, List<Integer> pending, HeadDirection direction, boolean circular
    ) {
        List<Integer> atHead = new ArrayList<>();
        List<Integer> above = new ArrayList<>();
        List<Integer> below = new ArrayList<>();
        for (int request : pending) {
            if (request == head) {
                atHead.add(request);
            } else if (request > head) {
                above.add(request);
            } else {
                below.add(request);
            }
        }

        List<Integer> result = new ArrayList<>(pending.size());
        result.addAll(atHead);
        if (direction == HeadDirection.UP) {
            above.sort(Comparator.naturalOrder());
            below.sort(circular ? Comparator.naturalOrder() : Comparator.reverseOrder());
            result.addAll(above);
            result.addAll(below);
        } else {
            below.sort(Comparator.reverseOrder());
            above.sort(circular ? Comparator.reverseOrder() : Comparator.naturalOrder());
            result.addAll(below);
            result.addAll(above);
        }
        return result;
    }

    private void validate(
        int currentCylinder,
        List<Integer> requests,
        int cylinderCount,
        DiskSchedulingAlgorithm algorithm,
        HeadDirection direction
    ) {
        if (cylinderCount < 1 || currentCylinder < 0 || currentCylinder >= cylinderCount) {
            throw new IllegalArgumentException("El cilindro actual está fuera del disco.");
        }
        if (requests == null || algorithm == null || direction == null) {
            throw new IllegalArgumentException(
                "Las solicitudes, el algoritmo y la dirección son obligatorios.");
        }
        for (Integer request : requests) {
            if (request == null || request < 0 || request >= cylinderCount) {
                throw new IllegalArgumentException("Hay una solicitud fuera del disco.");
            }
        }
    }
}
