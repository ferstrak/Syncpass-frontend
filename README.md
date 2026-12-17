# SyncPass - App Android

App para registrar la asistencia a talleres comunitarios escaneando un código QR y validando la ubicación GPS. Funciona sin internet: todo se guarda en el teléfono y se sincroniza con el backend cuando vuelve la conexión.

Hecha en Kotlin con Jetpack Compose. Se conecta al backend de SyncPass (4 microservicios Spring Boot).

## Tecnologías

- Jetpack Compose para las pantallas
- Room (SQLite) para guardar el catálogo de actividades y las colas de datos pendientes
- Retrofit para conectarse a los microservicios, con token JWT
- WorkManager para sincronizar automáticamente cuando hay red
- CameraX y ML Kit para escanear el QR
- ZXing para generar el QR del asistente
- Google Play Services Location para el GPS

## Perfiles

- **Docente:** crea proyectos, actividades y alumnos, asigna voluntarios, cambia el estado de las actividades y ve el resumen de asistencias y encuestas.
- **Alumno:** voluntario que pasa lista escaneando el QR en las actividades que tiene asignadas.
- **Asistente:** se registra, se inscribe en actividades, muestra su QR y responde la encuesta de satisfacción.

## Cómo funciona sin internet

Cada asistencia, encuesta o tarea del docente se guarda primero en Room con la marca isSynced en falso. Cuando hay conexión, WorkManager las envía en lotes al servidor y, según la respuesta, las marca como sincronizadas o guarda el motivo del rechazo.

También descarga el catálogo de actividades usando la fecha de la última sincronización, para traer solo lo que cambió. Antes de ir a terreno, el alumno sincroniza para bajar los inscritos y los códigos QR, y así puede pasar lista en modo avión.

## Cómo ejecutarla

1. Levantar los 4 microservicios del backend.
2. Abrir esta carpeta en Android Studio y esperar el Gradle Sync.
3. Conectar el celular por USB con la depuración USB activada.
4. Ejecutar conectar_dispositivos.bat, que conecta el celular a los puertos del backend (8081 a 8084) a través del cable.
5. Presionar Run en Android Studio.

Las direcciones del backend se configuran en app/build.gradle.kts.

## Usuarios de prueba

Contraseña para los tres: SyncPassDemo2026!

- docente@syncpass.example
- alumno@syncpass.example
- asistente@syncpass.example
