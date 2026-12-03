# Almacenamiento — pepedev-portfolio

Por qué los ficheros del portafolio viven en un bucket S3 en un bucket S3 (hoy Garage; el SDK es el de MinIO, válido para cualquier S3) y no en un directorio
del disco, y qué decisiones **no** volver a abrir sin motivo nuevo. Si llegas aquí para cambiar
algo, léete primero la sección 4: la mitad de este documento son opciones descartadas a
propósito, y volver a proponerlas sin un problema nuevo es dar vueltas en círculo.

Las decisiones del correo están en [CORREO.md](CORREO.md), que es el mismo tipo de documento
para el otro subsistema cerrado del proyecto.

## 1. Qué hay

Un solo bucket, `portfolio`, y una sola operación de escritura: `POST /admin/storage`. Todo lo
demás son lecturas públicas o borrados de huérfanos.

| Flujo | Lo dispara | Qué ocurre en el bucket |
|---|---|---|
| Subida | `POST /admin/storage?use=…` | `putObject` con clave `<uuid>.<ext>` + fila en `storage_files` con el uso |
| Listado | `GET /admin/storage` | `listObjects`; solo lee, no toca nada |
| Borrado manual | `DELETE /admin/storage/{name}` | `removeObject` **solo si nadie lo referencia** (409 si está en uso) |
| Sustituir el CV del perfil | `PUT /admin/profile` | `removeObject` del PDF anterior **solo si nadie lo usa** |
| Lectura | `GET /files/<uuid>.<ext>` | `getObject` y se devuelve al navegador |
| Descarga del CV | `GET /public/cv/{lang}` | nada: redirige (302) a la URL del CV |
| Huérfanos | **solo** al guardar proyecto o certificado | `removeObject` si nadie lo referencia |

Variables, todas en `.env.example`:

| Variable | Para qué | Default |
|---|---|---|
| `APP_S3_ENDPOINT` | dónde está el S3 (Garage) | `http://localhost:9000` |
| `APP_S3_ACCESS_KEY` / `APP_S3_SECRET_KEY` | credenciales | **sin default**, obligatorias |
| `APP_S3_BUCKET` | nombre del bucket | `portfolio` |
| `APP_S3_REGION` | región de la firma S3 | `us-east-1` |
| `APP_STORAGE_PUBLIC_URL` | base de las URLs que se guardan en la BD | `http://localhost:8080/files` |

`APP_STORAGE_DIR` ha desaparecido: no hay disco. `APP_STORAGE_PUBLIC_URL` se queda con su
nombre a propósito, porque es contrato público (ver §2).

## 2. La invariante: la URL pública no cambia de forma

`avatarUrl`, `cvUrlEs`, `cvUrlEn`, `thumbnailUrl`, `gallery[].url` e `imageUrl` ya están
guardados en la base de datos, y `GET /public/cv/{lang}` devuelve un **302** a la que haya
guardada. Es decir: las URLs del almacenamiento son datos, no una consecuencia.

Por eso la URL pública sigue siendo `{APP_STORAGE_PUBLIC_URL}/<uuid>.<ext>`, exactamente igual
que cuando servía el resource handler de Spring. Solo cambia quién hay detrás:

```
antes:  navegador → GET /files/x.png → Spring → disco
ahora: navegador → GET /files/x.png → API → S3 (Garage) → navegador
```

El cambio de storage, en la práctica, **no obliga a migrar ninguna fila**. Ese era el punto
del contrato y por eso `StorageService.baseName(String)` — del que dependen
`StorageReferenceChecker` y `OrphanFileCleaner` — no ha necesitado tocar una línea: el último
segmento de la URL sigue siendo la clave del objeto.

Lo que sí hay que tener en cuenta: cambiar `APP_STORAGE_PUBLIC_URL` **sí** es una migración de
datos, porque todas las filas guardadas dejan de coincidir. Por eso la variable conserva el
nombre aunque su significado haya cambiado, para que nadie la renombre creyendo que es un
detalle.

## 2.bis El uso se guarda (tabla `storage_files`)

Hasta la migración V7, el "uso" de un fichero (`avatar`, `thumbnail`, `gallery`, `image`, `cv`)
solo existía como parámetro de la subida y se perdía: al listar el bucket se deducía el tipo de
la extensión (`contentType`) y las referencias de quién apuntaba a qué, pero no había forma de
saber si un `<uuid>.jpg` era un avatar o una miniatura de proyecto. Eso obligaba al modal de
avatar del perfil a ofrecer **todas** las imágenes, porque ninguna estaba etiquetada.

La tabla `storage_files(file_name PK, use, created_at)` recuerda el uso declarado al subir. La
escribe `StorageService.store` y la lee `StorageService.list` para rellenar el campo `use` de
cada objeto.

Reglas, pensadas para no crear dos verdades:

- **Es solo una etiqueta.** NO participa en el borrado. `StorageReferenceChecker` sigue decidiendo
  si un fichero se puede borrar (perfil/proyectos/certificados) y `OrphanFileCleaner` sigue
  barriendo. Que un fichero tenga fila aquí no lo hace imborrable: si nadie lo referencia, se
  borra, y la fila se queda huérfana sin bloquear nada. Así una etiqueta equivocada no convierte
  un fichero en basura imborrable.
- **Ficheros sin fila.** Los anteriores a V7 (o subidos por otra vía) no tienen uso guardado. Al
  listar, `StorageReferenceChecker.inferUse` deduce el uso de quién los referencia —avatar si el
  perfil, miniatura/galería si un proyecto, imagen si un certificado— y si nadie los referencia,
  el uso sale `null` ("sin uso" en el panel). No hay migración de datos: se infiere en lectura.
- **Un uso por fichero.** Es lo que se eligió al subir. Si luego el mismo fichero pasa a usarse de
  otra forma, la etiqueta guardada no cambia, pero la inferencia de los sin-fila sí refleja el
  uso real. Para el mismo fichero con dos usos reales no hay caso hoy.
- **El guardado del uso es best-effort.** Va después del `putObject` y su fallo no rompe la subida:
  el fichero ya está en el bucket y el uso se podrá inferir igual.

Consumidores del campo `use`:

- **Modal de avatar de `/admin/perfil`**: ofrece los ficheros con `use = avatar` (más los sin uso,
  como imágenes que pueden serlo). Ya no mezcla miniaturas ni imágenes de certificado.
- **Modal de CV de `/admin/perfil`**: ofrece los PDF con `use = cv` (más los PDF sin uso, porque el
  CV es el único uso que admite PDF y no hay ambigüedad).
- **Panel de Medios**: cada tarjeta muestra el uso declarado bajo el tipo.

## 3. Por qué la API hace de proxy y no manda al navegador al S3

Era la decisión con más riesgo de la migración, y está descartada en la §4. Lo que se paga por
elegir el proxy:

- **La API mueve los bytes.** Es el precio real. Aquí son imágenes de portafolio de unos cientos
  de KB y el tráfico es bajo; si algún día/appareciese un vídeo o un portfolio con visitas de
  verdad, la respuesta es poner un CDN delante, no cambiar el contrato.
- **Un salto más en cada descarga.** Un `<img src>` son dos peticiones en vez de una.

Y lo que se gana:

- **El bucket sigue siendo privado.** No hay política de lectura anónima, así que la URL no
  sirve solo con conocerla: hoy el nombre es un UUID, pero quien pueda escribir en el bucket
  podría poner un `logo.png` y se serviría igual. Con el bucket público eso pasa; aquí no.
- **El navegador no necesita alcanzar el S3 nunca.** Esto es lo que decide el paso a Docker:
  dentro del compose, Garage es `http://garage:3900` y no está en Internet. Con URLs directas
  habría que publicar el S3 y darle un dominio; con el proxy, la API es la única que sale.
- **Se puede añadir autorización más adelante** sin cambiar nada de lo que hay delante: cuando
  haga falta proteger un fichero, se comprueba en el proxy y no hay URLs que retirar de la base
  de datos.

El proxy va en streaming (`StreamingResponseBody`) con la respuesta del S3 como origen, así que
no se bufferea el fichero en memoria, y el content type se deduce de la extensión —que sale de
los magic bytes, no del nombre que manda el cliente— para que lo que se anuncia y lo que se
comprueba no puedan separarse.

## 3.bis Gobierno del bucket desde el panel de Medios

El panel de Medios (`/admin/medios`) es la cara visible de `GET`/`DELETE /admin/storage`. Dos
decisiones que no volver a abrir sin motivo:

- **Un fichero en uso no se borra (409).** El borrado manual comparte criterio con
  `OrphanFileCleaner`: si perfil, un proyecto o un certificado siguen apuntando al fichero, el
  `DELETE` responde **409** y el detalle dice *dónde* se usa ("avatar del perfil", "miniatura
  del proyecto vault-qr"...). La alternativa —borrar con aviso y dejar la web pública con un
  hueco— se descartó: para borrar un fichero, primero se deja de usar, y el panel lo dice.
  `StorageReferenceChecker.usages()` es la única fuente de esa lista, y `isReferenced()` se
  apoya en ella para que no puedan desincronizarse.
- **La subida guía, no adivina.** `POST /admin/storage` acepta cinco usos (`avatar`,
  `thumbnail`, `gallery`, `image`, `cv`), cada uno con sus formatos y una recomendación en
  `StorageUse`. `GET /admin/storage/uses` los expone para que el front no duplique esas reglas.
  La recomendación es **orientativa**: la API no puede saber por los bytes si una imagen es "de
  galería" o "de avatar", así que solo se valida el formato (duro: 415/400) y las dimensiones
  se devuelven en la respuesta del `POST` (`{url,width,height}`, leídas de la cabecera con
  `ImageIO`, sin cargar la imagen entera) para que el panel avise si no encajan. Rechazar por
  dimensiones se descartó por frágil y por fricción.
- **Un CV por idioma; el avatar no se borra nunca.** Al guardar el perfil, `AdminProfileService`
  limpia los CV anteriores **solo si ya no los usa nadie**: el PDF que deja de ser CV ES/EN se borra
  del bucket, pero si estaba compartido (p. ej. el mismo PDF en los dos idiomas) o lo usa otra cosa,
  se queda. Un CV es el documento vigente —acumular versiones no aporta y confunde—, así que
  sustituirlo implica retirar el anterior. El **avatar**, en cambio, no se limpia jamás: el bucket
  puede tener varios y puede querer volver a uno; deshacerse de una imagen sobrante es cosa de
  Medios, que además avisa si sigue en uso. Proyectos y certificados también limpian, porque ahí el
  reemplazo es un cambio de contenido, no de identidad.

## 4. Lo que no hay, y por qué

Estas son decisiones, no despistes pendientes.

| No hay | Por qué |
|---|---|
| **Bucket con lectura anónima** | Haría innecesaria la URL estable de la §2 y que cualquier URL servida sea pública para siempre. Con el proxy, leer ya exige pasar por la API. |
| **URL presignada de MinIO** | Caduca, y como mucho a 7 días. Aquí las URLs se guardan en la base de datos para siempre: una presignada en el momento de subir el CV haría que el CV dejara de abrirse pasado ese plazo. Descartado por la caducidad, no por la complejidad. |
| **302 a una presignada corta en cada visita** | Arregla el anterior sin caducidad en la base de datos, pero obliga al navegador a alcanzar MinIO —imposible dentro de Docker— y gasta una petición extra en cada imagen. Se descarta con el §3. |
| **SDK de AWS v2 en lugar del de MinIO** | Son ~30 dependencias (netty, httpclient5, eventstream, tres clientes HTTP) para hablar con el mismo protocolo. Si algún día el destino fuese AWS, el protocolo S3 ya está: el cambio cabe en `S3Properties` y `MinioConfig`. |
| **`io.minio:minio` 9.x** | A partir de la 8.6 arrastra okhttp 5, que es Kotlin Multiplatform, y Maven no resuelve solo la variante `okhttp-jvm`: habría que añadirla a mano. Se usa la 8.5.17, con API idéntica para lo que se usa aquí. Subir de versión es un commit de una línea más ese `okhttp-jvm`. |
| **Barrido periódico de huérfanos** | Hoy los huérfanos se limpian al borrar o sustituir en proyecto, certificado o CV del perfil, que es donde se sabe que algo dejó de usarse. Los avatares sustituidos **no** se barren a propósito: se conservan por si se quiere volver a ellos (ver §3.bis). Listar el bucket entero para cazar huérfanos tiene sentido cuando hay muchas subidas que se quedan a medias; para un admin solo, no. Cuando se añada, listar es más barato que recorrer un sistema de ficheros. |
| **Versionado del bucket** | Sobra: cada nombre es un UUID distinto, así que una versión antigua nunca se sirve. El borrado es `removeObject` y no hay versiones que restaurar. |
| **Streaming multipart / resumed uploads** | Los ficheros se validan por magic bytes y se sube de una vez, con un límite de 5/10 MB. El troceado que hace el SDK por debajo ya está. |
| **CDN delante del proxy** | No hay tráfico que lo justifique. Es lo primero que se pone si algún día lo hay, y no obliga a cambiar nada de lo de aquí. |

## 5. Migración de `uploads/`

Los once ficheros que había en `uploads/` están ya en el bucket. La herramienta que lo hizo
sigue en el repo por si hay que repetirla (un bucket nuevo, otro entorno, un fichero que se
había quedado fuera):

```bash
cd api
./mvnw -o test -Dtest=UploadsToBucketMigrationIT
```

Es idempotente (si el objeto ya está, lo dice y lo deja), **relee del bucket cada objeto que
sube** para comprobar que trae los mismos bytes, y **no borra nada**.

### Por qué `uploads/` sigue ahí

Porque copiar se deshace y borrar el directorio no, y hasta que no se ha comprobado que la web
sirve las mismas imágenes desde el bucket, borrarlo es tires lo único que queda. El orden para
retirarlo, cuando toca:

1. La herramienta ha subido todo y ha releído todo.
2. `GET /files/<nombre>` devuelve los bytes de cada fichero de `uploads/`.
3. Se revisan en la web las páginas con imágenes: portada, un proyecto con galería, el CV.
4. Solo entonces, `uploads/` se borra o se archiva.

## 6. Cómo se comprueban estas decisiones

270 tests en total. `./mvnw -o clean test` desde `api/`, sin S3 levantado: el SDK va
mockeado. El único que toca el servidor es el de la migración, y no lo recoge la suite.

| Decisión | Test |
|---|---|
| El proxy no busca en el bucket un nombre que no es `UUID.ext` | `FileServingControllerTest.unNombreQueNoEsDelStorageNiSiquieraSeBuscaEnElBucket` |
| Objeto que no está es 404, S3 caído es 500 | `FileServingControllerTest.objetoQueNoEstaEnElBucketEs404YNo500`, `…siElBucketNoRespondeEs500YNoUn404Enganoso` |
| El 304 no vuelve a bajar el objeto | `FileServingControllerTest.conIfNoneMatchIgualDevuelve304SinVolverABuscarElObjeto` |
| El content type sale de la extensión | `FileServingControllerTest.elContentTypeSeSacaDeLaExtensionNoDeLoQueDigaElCliente` |
| El bucket se crea al arrancar si falta, con su región | `StorageServiceBootstrapTest.creaElBucketConSuRegionSiNoExiste` |
| Si el S3 no responde, la app no arranca | `StorageServiceBootstrapTest.siMinioNoRespondeFallaAlArrancarDiciendoQueMinio` |
| Se sube al bucket correcto, con el content type y los bytes de verdad | `StorageServiceTest.pngAvatarSeGuardaConUrlPublicaYNombreUUID` |
| Subir guarda el uso declarado en la tabla | `StorageServiceTest.subirGuardaElUsoDeclaradoEnLaTabla` |
| El listado expone el uso guardado y lo infiere si no hay fila | `StorageServiceTest.listExponerElUsoDeclaradoYLoInfierelaSiNoHayFila` |
| La inferencia de uso acierta por cada referencia | `StorageReferenceCheckerTest.inferUseDeduceElUsoDeQuienLoReferencia`, `…inferUseEsNullSiNadieLoReferencia` |
| Las dimensiones salen de la cabecera; un PDF no las tiene | `StorageServiceTest.imageSizeLeeLasDimensionesDeUnPng`, `…imageSizeEsNullParaUnPdf` |
| Un fichero en uso no se borra: 409 con dónde se usa | `ApiErrorContractTest.storageEnUsoAlBorrar_409ConDetalleDeDondeSeUsa` |
| Un fichero libre se borra: 204 | `ApiErrorContractTest.storageLibreAlBorrar_204` |
| La guía de usos se expone con sus formatos | `ApiErrorContractTest.storageUsesDevuelveLosCincoUsosConRecomendacion` |
| Un CV sustituido se limpia; el avatar nunca | `AdminProfileServiceTest.updateLimpiaLosCvAntiguosPeroNuncaElAvatar` |
| Se sabe dónde se usa cada fichero | `StorageReferenceCheckerTest.usagesNombraElProyectoDeLaMiniaturaYDeLaGaleria` y siguientes |
| Solo se toca lo que es clave de objeto | `StorageServiceTest.isManagedNameEsLaFronteraDelBucket`, `StorageServiceTest.deleteByUrlNoMandaAlBucketUnaClaveQueNoEsDelStorage` |
| La migración sube, relee y es idempotente | `UploadsToBucketMigrationIT` (opt-in, no lo corre la suite) |

`StorageReferenceChecker` y `OrphanFileCleaner` siguen igual y sus tests no han cambiado: la
comprobación de referencias es contra la base de datos y el borrado es una llamada a
`deleteByName`, que ya no tiene nada de disco dentro. Lo que hace S3 es más simple, no más
complicado. El único test que sí cambió es `AdminProfileServiceTest`, porque el perfil ahora limpia
los CV anteriores (el avatar no) al guardar (ver §3.bis).

## 7. Referencia rápida

```
S3Properties (endpoint, claves, bucket, región) + MinioConfig → MinioClient
StorageService
  ├── store(use, fichero)  → valida magic bytes y tamaño, putObject, guarda el uso, devuelve URL
  ├── list() → lista el bucket (recursive), con URL, tamaño, content type y uso
  ├── imageSize(fichero) → dimensiones desde la cabecera, null si no es imagen
  ├── deleteByUrl / deleteByName → removeObject, best-effort
  ├── baseName(url) / isManagedName(name) → qué es una clave de objeto
  └── ensureBucket() → @PostConstruct: crea el bucket si falta
FileServingController  → GET /files/{name}, proxy en streaming, 304 con If-None-Match
StorageFileRepository  → uso declarado por fichero (tabla storage_files, migración V7)
OrphanFileCleaner      → borra lo que ya no referencia nadie (proyectos, certificados y CV del perfil; el avatar nunca)
StorageReferenceChecker → usages(fileName): dónde se usa; inferUse(fileName): uso si no hay fila
StorageUse             → label + formatos + recomendación de cada tipo de subida
```

## 8. Qué queda para el paso a Docker y a Nuxt

Nada de esto está hecho, y nada de ello bloquea lo que sí está:

- **MinIO ya no se usa como servidor**: se probó externo y finalmente el storage vive en el
  compose con **Garage** (ver §9). Solo se cambia `APP_S3_ENDPOINT` y las credenciales; el SDK
  `io.minio` es S3-compatible, así que la API no cambia (de ahí que `MinioConfig` conserve el nombre).
- **Que la API alcance a Garage por la red del compose**, y que `APP_STORAGE_PUBLIC_URL` pase a ser el dominio público detrás del proxy TLS.
- **Que Nuxt consuma `/files/**`** sin cambios: es la misma URL de siempre, así que el front
  no necesita enterarse de nada.
- **Copiar el bucket al desplegar en Hostinger**, donde los ficheros de producción dejarán de
  estar en el `tarball` que hoy se manda por `rsync`. Es el punto donde sí hace falta decidir
  entre volúmenes y réplicas.

## 9. Garage en el compose: bucket público y CV privado

El storage vuelve al stack, ahora con **Garage** (`dxflrs/garage`, un nodo, `docker/garage.toml`):

- **Bucket público** (`APP_S3_BUCKET`, cuota 5 GB): avatar, miniaturas, galería, certificados.
  En producción se lee anónimo por `files.<dominio>` → endpoint web de Garage (3902), y
  `APP_STORAGE_PUBLIC_URL` apunta ahí. En dev sigue el proxy de la API en `/files`.
- **Bucket privado** (`APP_S3_PRIVATE_BUCKET`): solo el CV. Sin acceso web; `GET /files/*.pdf`
  da 404. `GET /public/cv/{lang}` responde 302 a una URL firmada de 5 minutos, firmada con
  `APP_S3_PUBLIC_ENDPOINT` (`s3.<dominio>` → garage:3900), porque la firma incluye el host.
- El bucket se elige por extensión (`StorageService.bucketFor`): el PDF es solo el CV.
- La clave de la app la crea Garage al arrancar (`--default-bucket`); `scripts/garage-init.sh`
  crea el bucket privado, da permisos, pone cuotas y activa la web del público.
- CVs subidos antes de este cambio siguen en el bucket público: hay que volver a subirlos.
