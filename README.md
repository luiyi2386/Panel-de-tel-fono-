# Panel de burbujas

App Android (Kotlin, sin librerías extra) con un panel de controles flotante de botones de burbuja.

## Subir a GitHub y compilar el APK
1. Crea un repositorio nuevo en github.com (botón "New", ponle un nombre, déjalo vacío).
2. Sube TODO el contenido de esta carpeta (incluida la carpeta oculta `.github`) con "Add file > Upload files".
3. Abre la pestaña **Actions**. Se ejecuta solo "Compilar APK" (o ejecútalo con "Run workflow").
4. Cuando termine (palomita verde, unos 5 min), entra a esa ejecución y descarga **PanelBurbujas-APK** en "Artifacts". Dentro está `app-debug.apk`.
5. Instálalo en el teléfono (permite "instalar apps desconocidas").

## Primer uso
Abre la app > "Pedir todos los permisos" y da cada uno > "Iniciar panel". Aparece una barrita blanca en el borde derecho: tócala para abrir el panel (o toca la notificación).
