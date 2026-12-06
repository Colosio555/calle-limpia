# Calle Clara

Primera versión de una app Android en Kotlin para reportar baches y fallas de alumbrado.

## Funciones incluidas

- Crear un reporte con categoría, descripción y foto tomada con la cámara del teléfono.
- Obtener la ubicación actual con GPS al guardar el reporte.
- Centrar el mapa en la ubicación actual con el botón «Mi ubicación».
- Guardar reportes y fotografías localmente en SQLite y en el almacenamiento privado de la app.
- Sincronizar tipo, descripción, ubicación y fecha con Supabase; los reportes pendientes se conservan localmente si no hay conexión.
- Consultar la lista de reportes.
- Mostrar OpenStreetMap con MapLibre y dibujar los reportes guardados como puntos en el mapa.
- Ejecutar el guardado y la lectura de SQLite en un hilo de trabajo (`reportes-db`).

## Abrir en Android Studio

1. Abre esta carpeta como proyecto en Android Studio.
2. Espera a que Gradle sincronice y selecciona un emulador o conecta un teléfono Android.
3. Ejecuta la configuración `app`. El mapa base de OpenStreetMap se carga por internet y no requiere una clave de Google Maps ni configurar facturación en Google Cloud.

En el primer reporte, concede permiso de ubicación. La cámara se abre mediante la app de cámara del sistema; la versión inicial guarda la imagen de vista previa.

## Tecnologías

- Kotlin, Jetpack Compose y Material 3.
- SQLite mediante `SQLiteOpenHelper`.
- MapLibre Native para Android y teselas raster de OpenStreetMap.
- Google Play services Location.

## Conectar Supabase

1. Crea un proyecto en [Supabase](https://supabase.com/).
2. En el proyecto, abre **SQL Editor**, crea una consulta y ejecuta [`supabase/setup.sql`](supabase/setup.sql). Esto crea la tabla y permite que la app lea y agregue reportes públicos; no permite editarlos ni borrarlos.
3. En **Project Settings > API**, copia el **Project URL** y la **publishable key** (`sb_publishable_...`). No uses `service_role` ni una secret key en la app.
4. Copia `secrets.properties.example` a `secrets.properties` en la raíz del proyecto y reemplaza sus valores.
5. Sincroniza Gradle y vuelve a ejecutar la app. Al guardar, se suben los reportes y al abrir se descargan los de otros dispositivos.

Las claves de `secrets.properties` se excluyen de Git mediante `.gitignore`. La clave publicable se incluye en una app Android y no es un secreto; la protección de este ejemplo depende de las políticas RLS del SQL. Las fotos permanecen en el almacenamiento privado del teléfono y no se sincronizan en esta primera versión.

El mapa requiere conexión a internet; muestra la atribución de OpenStreetMap y usa sus teselas estándar solo para navegación interactiva, sin descarga previa ni modo sin conexión.
