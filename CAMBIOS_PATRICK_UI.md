# Cambios de interfaz propuestos para Fulbazo

Base: copia ZIP proporcionada como rama dev. No incluye historial Git; verificar el commit remoto antes de integrar.

## Grupos para commits posteriores

1. Registro: encabezados de sección para perfil, contacto y acceso. Se mantienen los campos y reglas existentes.
2. Mapa: filtros seleccionados más visibles, marcador destacado y acción para limpiar un filtro sin resultados.
3. Tarjetas: jerarquía de información, bloque de fecha y presentación de cupos.
4. Estados: superficies para carga vacía y errores, con acción de reintento existente.
5. Detalle de partido: sección de jugadores con presentación en tarjeta y dos columnas cuando el ancho es reducido.
6. Perfil y estadísticas: separación de puntuaciones, valores de habilidades destacados y tarjetas de comentarios.

## Validación pendiente

La compilación y pruebas requieren ejecutarse fuera del entorno restringido y con la configuración Android/Firebase del proyecto. Revisar modo claro y oscuro, TalkBack, fuentes grandes, tamaños de pantalla y servicios reales. El error de descarga de losas continúa agrupando causas distintas como desconexión; no se cambió su lógica. No se han creado commits ni ramas.
