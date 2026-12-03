# Guía de uso de MicroKernel Console

## 1. Iniciar la aplicación

Desde la carpeta `Microkernel`, ejecute:

```bash
./frontWeb/run.sh
```

Después abra en el navegador:

**http://localhost:8081**

La consola permanece sincronizada automáticamente cada 3 segundos. El botón **Actualizar ahora** también permite solicitar el estado actual de forma inmediata.

## 2. Navegación

El menú lateral permite cambiar entre las siguientes áreas:

- **Resumen:** estado general, cola de procesos, memoria y actividad reciente.
- **Procesos:** creación y configuración del planificador.
- **Memoria:** visualización y compactación de la RAM simulada.
- **Archivos:** creación de archivos y carpetas.
- **Entradas / Salida:** simulación de planificación de discos.
- **Seguridad:** inicio de sesión y registro de auditoría.

## 3. Resumen del sistema

La pantalla inicial muestra cuatro indicadores:

- **Procesos:** cantidad total y procesos que se encuentran ejecutándose.
- **Memoria usada:** RAM asignada y cantidad todavía disponible.
- **Bloques libres:** bloques libres del sistema de archivos e inodos disponibles.
- **Dispositivos I/O:** número de discos creados.

El botón **Ejecutar un tick** avanza el planificador una unidad de tiempo. Un tick hace progresar la ejecución o cambia el turno del proceso activo según el algoritmo configurado.

## 4. Gestión de procesos

### Crear y agregar proceso

Complete cada campo antes de presionar el botón:

- **Nombre del proceso:** nombre descriptivo que aparecerá en las tablas. Ejemplo: `editor`.
- **Prioridad:** número entero mayor o igual que cero. Puede usarse por el algoritmo de prioridad.
- **Ráfaga de CPU:** número de ticks requeridos para completar el proceso. Debe ser mayor que cero.
- **Memoria requerida:** cantidad solicitada al gestor de memoria, expresada en KB.

Al crear el proceso, el sistema le asigna un PID automático. Si no hay memoria suficiente, el proceso puede quedar bloqueado.

### Configurar planificador

- **Round Robin:** reparte la CPU por turnos. Cada proceso recibe como máximo el tiempo indicado por Quantum.
- **Prioridad:** favorece al proceso con mayor valor de prioridad.
- **SJF:** selecciona primero el proceso con la ráfaga restante más corta.
- **Quantum:** cantidad de ticks que puede usar un proceso antes de ceder el turno en Round Robin.

Presione **Aplicar configuración** para guardar los cambios.

La tabla permite identificar el PID, el estado, la ráfaga restante, el uso de CPU y la memoria asignada.

## 5. Memoria

La sección presenta:

- **Esquema:** organización dinámica de la memoria simulada.
- **Estrategia:** algoritmo de asignación utilizado.
- **Memoria libre:** espacio aún disponible.
- **Fragmentación externa:** memoria libre separada en bloques no contiguos.

Los bloques morados están asignados a procesos y los bloques rayados están libres. Coloque el cursor sobre un bloque para conocer su posición inicial y su tamaño.

El botón **Compactar bloques libres** desplaza los bloques usados y agrupa las regiones libres. Esto reduce la fragmentación externa, pero puede modificar las posiciones físicas asignadas.

## 6. Sistema de archivos

- **Ruta del recurso:** ubicación absoluta desde la raíz. Ejemplos válidos: `/documentos` o `/documentos/informe.txt`.
- **Tamaño del archivo:** espacio ocupado por un archivo, expresado en bytes. Este dato solo se utiliza al crear archivos.

### Crear archivo nuevo

Ingresa una ruta y un tamaño. El sistema crea un archivo con el tamaño indicado.

### Crear carpeta nueva

Ingresa la ruta deseada y presiona **Crear carpeta nueva**. El campo de tamaño no afecta a las carpetas.

La lista inferior muestra los recursos creados, su tipo y su tamaño cuando corresponde.

## 7. Entradas y salida

Esta sección simula cómo un disco selecciona la siguiente solicitud que atenderá.

- **Nombre del disco:** identificador. Si no existe, el sistema crea uno nuevo.
- **Cabezal inicial:** cilindro donde se encuentra inicialmente el cabezal.
- **Solicitudes pendientes:** lista de cilindros separados por comas. Ejemplo: `98,183,37,122,14,124,65,67`.
- **Algoritmo:** método de planificación del disco.

### Algoritmos disponibles

- **FCFS:** atiende las solicitudes en el orden recibido.
- **SSTF:** selecciona primero la solicitud más cercana al cabezal.
- **SCAN:** mueve el cabezal en una dirección atendiendo solicitudes en su recorrido.
- **C_SCAN:** variante circular de SCAN que vuelve al inicio después de alcanzar el extremo.

Presione **Calcular planificación**. Los cilindros aparecerán como una secuencia circular desde el primero hasta el último atendido.

## 8. Seguridad y auditoría

En el inicio predeterminado:

- **Usuario:** `root`
- **Contraseña:** `12345678`

Presione **Iniciar sesión segura** para crear una sesión. Si las credenciales son incorrectas, se mostrará un mensaje de error.

La auditoría registra acciones como accesos, operaciones y cambios realizados. Cada entrada indica la hora, el recurso, la acción y si fue permitida o denegada.

## 9. Mensajes de confirmación

Las operaciones muestran una notificación breve en la esquina inferior derecha. Revise la tabla, el mapa o la auditoría si necesita confirmar visualmente el efecto de una acción.
