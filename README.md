# wdLinks

Aplicación Android de gestión de enlaces Floccus con sincronización WebDAV, grupos, favoritos, lector y revisión de la colección. Autor: Ángel.

## Versión 1.0.3

Sin etiquetas en la interfaz: fuera el campo de etiqueta al añadir y editar enlaces y fuera el bloque de etiquetas de las sugerencias de búsqueda. Los datos ya guardados no se borran.

## Versión 1.0.2

Optimización sin quitar opciones: fuera dependencias sin uso (Firebase AI/App Check, Retrofit, Moshi e interceptor de registro de OkHttp) y plugins Google Services/Secrets; release minificada con recorte de recursos y PNG comprimidos; APK solo arm64-v8a y recursos es/en; `allowBackup=false`; Actions genera la APK release en cada cambio en `main` y la publica como descarga pública.

Privacidad: sin analítica ni informes de fallos; la aplicación solo se conecta a los servidores WebDAV/Floccus que configures y a los enlaces que abras.
