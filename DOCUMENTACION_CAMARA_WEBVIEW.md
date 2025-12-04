# 📸 Documentación: Permisos y Configuración de Cámara en WebView

## 📋 Tabla de Contenidos
1. [Requisitos Previos](#requisitos-previos)
2. [Permisos en AndroidManifest.xml](#permisos-en-androidmanifestxml)
3. [Configuración del WebView](#configuración-del-webview)
4. [Manejo de Permisos en Tiempo de Ejecución](#manejo-de-permisos-en-tiempo-de-ejecución)
5. [FileProvider para Captura de Fotos](#fileprovider-para-captura-de-fotos)
6. [Polyfill de MediaDevices](#polyfill-de-mediadevices)
7. [Requisitos de Seguridad](#requisitos-de-seguridad)
8. [Resumen de Flujo](#resumen-de-flujo)

---

## 🔧 Requisitos Previos

### Dependencias Necesarias
```kotlin
// En build.gradle.kts (app)
implementation("androidx.core:core-ktx:1.x.x")
implementation("androidx.activity:activity-ktx:1.x.x")
```

### Imports Requeridos en Kotlin
```kotlin
import android.Manifest
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
```

---

## 📝 Permisos en AndroidManifest.xml

### 1. Permisos de Cámara
```xml
<!-- Permiso para usar la cámara -->
<uses-permission android:name="android.permission.CAMERA" />

<!-- Declarar que la app puede usar la cámara (pero no es obligatoria) -->
<uses-feature 
    android:name="android.hardware.camera" 
    android:required="false" />
<uses-feature 
    android:name="android.hardware.camera.autofocus" 
    android:required="false" />
```

**Explicación:**
- `CAMERA`: Permiso necesario para acceder a la cámara del dispositivo
- `uses-feature` con `required="false"`: Permite que la app se instale en dispositivos sin cámara (opcional)

### 2. Permisos de Almacenamiento (para descargas)
```xml
<!-- Solo para Android 12 y anteriores -->
<uses-permission 
    android:name="android.permission.READ_EXTERNAL_STORAGE" 
    android:maxSdkVersion="32" />
<uses-permission 
    android:name="android.permission.WRITE_EXTERNAL_STORAGE" 
    android:maxSdkVersion="32" />
```

**Explicación:**
- Necesarios para guardar fotos capturadas y descargar archivos
- `maxSdkVersion="32"`: Solo se aplican hasta Android 12L (API 32)
- Android 13+ usa scoped storage automáticamente

### 3. Permisos de Red
```xml
<!-- Acceso a Internet -->
<uses-permission android:name="android.permission.INTERNET" />

<!-- Verificar estado de la red -->
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

### 4. Permisos de Ubicación (opcional)
```xml
<!-- Si la webapp necesita geolocalización -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
```

### 5. Configuración de Red (importante)
```xml
<application
    ...
    android:usesCleartextTraffic="true"
    android:networkSecurityConfig="@xml/network_security_config">
```

**⚠️ Importante:** Para producción, usa **HTTPS** y no habilites `usesCleartextTraffic`.

---

## ⚙️ Configuración del WebView

### 1. Habilitar JavaScript y APIs de Medios
```kotlin
binding.webView.apply {
    settings.apply {
        // Fundamental para webapps modernas
        javaScriptEnabled = true
        
        // Necesario para localStorage y sessionStorage
        domStorageEnabled = true
        databaseEnabled = true
        
        // Permitir acceso a archivos
        allowFileAccess = true
        allowContentAccess = true
        
        // APIs de medios
        mediaPlaybackRequiresUserGesture = false
        javaScriptCanOpenWindowsAutomatically = true
        
        // Habilitar geolocalización
        setGeolocationEnabled(true)
        
        // User Agent compatible con MediaDevices API
        val customUserAgent = userAgentString.replace("Mobile", "Mobile Chrome/120.0.0.0")
        userAgentString = customUserAgent
    }
}
```

### 2. Configurar WebChromeClient para Permisos
```kotlin
webChromeClient = object : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest?) {
        request?.let { permRequest ->
            // Verificar si se solicita acceso a la cámara
            if (permRequest.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                context?.let { ctx ->
                    if (ContextCompat.checkSelfPermission(
                            ctx,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        // Ya tenemos el permiso, concederlo al WebView
                        permRequest.grant(permRequest.resources)
                    } else {
                        // Solicitar el permiso al usuario
                        pendingPermissionRequest = permRequest
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            } else {
                // Otros permisos se conceden directamente
                permRequest.grant(permRequest.resources)
            }
        }
    }
}
```

**Recursos de Permisos Disponibles:**
- `PermissionRequest.RESOURCE_VIDEO_CAPTURE`: Cámara
- `PermissionRequest.RESOURCE_AUDIO_CAPTURE`: Micrófono
- `PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID`: Media protegida
- `PermissionRequest.RESOURCE_MIDI_SYSEX`: MIDI

---

## 🔐 Manejo de Permisos en Tiempo de Ejecución

### 1. Variables de Clase
```kotlin
class SecondFragment : Fragment() {
    // Variable para almacenar la solicitud de permisos del WebView
    private var pendingPermissionRequest: PermissionRequest? = null
    
    // Variable para almacenar la URI de la foto capturada
    private var cameraPhotoUri: Uri? = null
}
```

### 2. Launcher para Permisos de Cámara
```kotlin
private val cameraPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
) { isGranted ->
    if (isGranted) {
        Log.d("Fragment", "Permiso de cámara concedido")
        // Conceder el permiso al WebView
        pendingPermissionRequest?.grant(pendingPermissionRequest?.resources)
    } else {
        Log.e("Fragment", "Permiso de cámara denegado")
        // Denegar el permiso al WebView
        pendingPermissionRequest?.deny()
        
        // Mostrar mensaje al usuario
        Snackbar.make(
            binding.root,
            "Permiso de cámara denegado. La webapp no podrá usar la cámara.",
            Snackbar.LENGTH_LONG
        ).show()
    }
    pendingPermissionRequest = null
}
```

**Flujo:**
1. La webapp solicita acceso a la cámara (`getUserMedia()`)
2. El WebView dispara `onPermissionRequest()`
3. Se verifica si Android ya tiene el permiso
4. Si no, se lanza el diálogo de permisos del sistema
5. El resultado se pasa de vuelta al WebView

---

## 📁 FileProvider para Captura de Fotos

### 1. Declaración en AndroidManifest.xml
```xml
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/file_paths" />
</provider>
```

### 2. Configuración de file_paths.xml
```xml
<!-- res/xml/file_paths.xml -->
<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- Directorio de caché interno -->
    <cache-path name="cache" path="." />
    
    <!-- Directorio de archivos interno -->
    <files-path name="files" path="." />
    
    <!-- Almacenamiento externo -->
    <external-path name="external" path="." />
    
    <!-- Almacenamiento externo específico de la app -->
    <external-files-path name="external_files" path="." />
</paths>
```

### 3. Manejo de File Chooser

#### Variables Necesarias

Antes de implementar el file chooser, necesitas declarar estas variables en tu Fragment/Activity:

```kotlin
// Callback que el WebView usa para recibir el archivo seleccionado
// Se guarda temporalmente mientras el usuario selecciona el archivo
private var filePathCallback: ValueCallback<Array<Uri>>? = null

// URI temporal para guardar la foto capturada con la cámara
// Necesaria porque la cámara guarda la foto en una ubicación específica
private var cameraPhotoUri: Uri? = null
```

#### ¿Qué es `fileChooserLauncher`?

`fileChooserLauncher` es un **Activity Result Launcher** que maneja el resultado cuando el usuario:
1. **Toma una foto** con la cámara, o
2. **Selecciona un archivo** de la galería

Es la forma moderna (Activity Result API) de manejar resultados de actividades, reemplazando el antiguo `onActivityResult()`.

**Definición del launcher:**
```kotlin
// Launcher para capturar imágenes desde la cámara o galería
// Se registra en la clase del Fragment/Activity
private val fileChooserLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    // Este callback se ejecuta cuando el usuario termina de seleccionar
    
    val resultUris = if (result.data?.data != null) {
        // Caso 1: Usuario seleccionó un archivo desde la galería
        // result.data.data contiene la URI del archivo seleccionado
        arrayOf(result.data?.data!!)
    } else if (cameraPhotoUri != null) {
        // Caso 2: Usuario tomó una foto con la cámara
        // La foto se guardó en cameraPhotoUri (definido antes de abrir la cámara)
        arrayOf(cameraPhotoUri!!)
    } else {
        // Caso 3: Usuario canceló o hubo un error
        null
    }
    
    // Enviar el resultado de vuelta al WebView
    // El WebView está esperando este callback para continuar
    filePathCallback?.onReceiveValue(resultUris)
    
    // Limpiar las variables para la próxima selección
    filePathCallback = null
    cameraPhotoUri = null
}
```

#### Flujo Completo del File Chooser

```
┌─────────────────────────────────────────────────────────────────┐
│  1. Usuario toca <input type="file"> en la webapp               │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  2. WebView dispara onShowFileChooser()                         │
│     - Se guarda filePathCallback para usarlo después            │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  3. Se crea chooserIntent con opciones:                         │
│     - Intent de cámara (MediaStore.ACTION_IMAGE_CAPTURE)        │
│     - Intent de galería (Intent.ACTION_GET_CONTENT)             │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  4. fileChooserLauncher.launch(chooserIntent)                   │
│     - Abre el selector de Android (cámara o galería)            │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  5. Usuario toma foto o selecciona archivo                      │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  6. Resultado vuelve al callback del fileChooserLauncher        │
│     - Se determina si es foto de cámara o archivo de galería    │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  7. filePathCallback.onReceiveValue(resultUris)                 │
│     - Se envía la URI del archivo al WebView                    │
│     - La webapp recibe el archivo ✅                            │
└─────────────────────────────────────────────────────────────────┘
```

#### Implementación de onShowFileChooser

```kotlin
override fun onShowFileChooser(
    webView: WebView?,
    filePathCallback: ValueCallback<Array<Uri>>?,
    fileChooserParams: FileChooserParams?
): Boolean {
    // Guardar el callback para usarlo cuando el usuario termine
    // IMPORTANTE: Si ya había un callback pendiente, cancelarlo
    this@SecondFragment.filePathCallback?.onReceiveValue(null)
    this@SecondFragment.filePathCallback = filePathCallback
    
    // Crear Intent para capturar foto con la cámara
    val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
    val photoFile = createImageFile()
    
    photoFile?.let { file ->
        // Crear URI segura usando FileProvider
        cameraPhotoUri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            file
        )
        // Indicar a la cámara dónde guardar la foto
        cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraPhotoUri)
    }
    
    // Crear Intent para seleccionar desde galería
    val galleryIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
        type = "image/*"
        addCategory(Intent.CATEGORY_OPENABLE)
    }
    
    // Combinar ambos en un chooser (selector)
    // El usuario verá opciones: Cámara, Galería, Archivos, etc.
    val chooserIntent = Intent.createChooser(galleryIntent, "Seleccionar imagen")
    chooserIntent.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
    
    // Lanzar el selector y esperar resultado
    // El resultado llegará al callback de fileChooserLauncher
    fileChooserLauncher.launch(chooserIntent)
    return true
}
```

#### Función Helper para Crear Archivo Temporal

```kotlin
private fun createImageFile(): File? {
    return try {
        // Generar nombre único basado en timestamp
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val imageFileName = "JPEG_${timeStamp}_"
        
        // Usar directorio de archivos externos de la app
        val storageDir = requireContext().getExternalFilesDir(null)
        
        // Crear archivo temporal
        File.createTempFile(imageFileName, ".jpg", storageDir)
    } catch (e: Exception) {
        Log.e("WebView", "Error al crear archivo de imagen", e)
        null
    }
}
```

#### Resumen de Variables

| Variable | Tipo | Propósito |
|----------|------|-----------|
| `filePathCallback` | `ValueCallback<Array<Uri>>?` | Callback del WebView para recibir el archivo |
| `cameraPhotoUri` | `Uri?` | URI donde se guarda la foto de la cámara |
| `fileChooserLauncher` | `ActivityResultLauncher` | Launcher que maneja el resultado de la selección |

---

## 🔌 Polyfill de MediaDevices

### Problema
Algunas versiones de WebView no implementan completamente la API `MediaDevices.getSupportedConstraints()`, lo que causa errores en librerías de escaneo de códigos de barras.

### Solución: Inyectar Polyfill
```kotlin
private fun injectMediaDevicesPolyfill(webView: WebView?) {
    val polyfillScript = """
        (function() {
            console.log('Inyectando polyfill para MediaDevices...');
            
            if (navigator.mediaDevices && !navigator.mediaDevices.getSupportedConstraints) {
                navigator.mediaDevices.getSupportedConstraints = function() {
                    return {
                        aspectRatio: true,
                        deviceId: true,
                        facingMode: true,
                        frameRate: true,
                        height: true,
                        width: true,
                        zoom: true,
                        // ... más constraints
                    };
                };
                console.log('Polyfill instalado correctamente');
            }
        })();
    """.trimIndent()
    
    webView?.evaluateJavascript(polyfillScript, null)
}
```

### Cuándo Inyectar
```kotlin
webViewClient = object : WebViewClient() {
    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        injectMediaDevicesPolyfill(view)
    }
    
    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        injectMediaDevicesPolyfill(view)
    }
}
```

---

## 🔒 Requisitos de Seguridad

### ⚠️ HTTPS es OBLIGATORIO

**La API `getUserMedia()` SOLO funciona con:**
- URLs con protocolo `https://`
- `localhost` o `127.0.0.1` (solo para desarrollo)

**NO funciona con:**
- URLs con `http://` (excepto localhost)
- IPs locales como `http://192.168.x.x`

### Solución para Desarrollo
Usa un túnel HTTPS como:

1. **ngrok**
```bash
ngrok http 5173
# Resultado: https://abc123.ngrok-free.app
```

2. **localtunnel**
```bash
lt --port 5173
```

3. **Cloudflare Tunnel**
```bash
cloudflared tunnel --url http://localhost:5173
```

### Producción
- Usa un dominio con certificado SSL válido
- Deshabilita `usesCleartextTraffic` en AndroidManifest
- Implementa `network_security_config.xml` restrictivo

---

## 📊 Resumen de Flujo

### Flujo Completo de Acceso a la Cámara

```mermaid
graph TD
    A[Webapp solicita cámara] --> B[navigator.mediaDevices.getUserMedia]
    B --> C{Polyfill instalado?}
    C -->|No| D[Inyectar polyfill]
    D --> E[WebView dispara onPermissionRequest]
    C -->|Sí| E
    E --> F{Permiso Android otorgado?}
    F -->|No| G[Mostrar diálogo de permisos]
    G --> H{Usuario acepta?}
    H -->|Sí| I[Conceder permiso al WebView]
    H -->|No| J[Denegar permiso al WebView]
    F -->|Sí| I
    I --> K[Webapp accede a la cámara]
    J --> L[Webapp recibe error]
```

### Checklist Rápido

#### ✅ AndroidManifest.xml
- [ ] `<uses-permission android:name="android.permission.CAMERA" />`
- [ ] `<uses-feature android:name="android.hardware.camera" android:required="false" />`
- [ ] `<provider>` de FileProvider configurado
- [ ] `android:usesCleartextTraffic="true"` (solo desarrollo)

#### ✅ WebView Settings
- [ ] `javaScriptEnabled = true`
- [ ] `domStorageEnabled = true`
- [ ] `allowFileAccess = true`
- [ ] `mediaPlaybackRequiresUserGesture = false`
- [ ] `setGeolocationEnabled(true)`

#### ✅ WebChromeClient
- [ ] `onPermissionRequest()` implementado
- [ ] Verificación de `RESOURCE_VIDEO_CAPTURE`
- [ ] Launcher de permisos configurado
- [ ] `onShowFileChooser()` implementado (opcional)

#### ✅ Código Kotlin
- [ ] Variables `pendingPermissionRequest` y `cameraPhotoUri`
- [ ] `cameraPermissionLauncher` registrado
- [ ] Polyfill de MediaDevices inyectado
- [ ] FileProvider configurado para fotos

#### ✅ Seguridad
- [ ] URL con HTTPS (o localhost para desarrollo)
- [ ] Certificado SSL válido (producción)

---

## 🎯 Código Completo Mínimo

### Fragment/Activity
```kotlin
class MyFragment : Fragment() {
    private var pendingPermissionRequest: PermissionRequest? = null
    
    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingPermissionRequest?.grant(pendingPermissionRequest?.resources)
        } else {
            pendingPermissionRequest?.deny()
        }
        pendingPermissionRequest = null
    }
    
    private fun setupWebView() {
        binding.webView.apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.let { permRequest ->
                        if (permRequest.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                            if (ContextCompat.checkSelfPermission(
                                    requireContext(),
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                permRequest.grant(permRequest.resources)
                            } else {
                                pendingPermissionRequest = permRequest
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        } else {
                            permRequest.grant(permRequest.resources)
                        }
                    }
                }
            }
            
            loadUrl("https://tapi-webapp.com")
        }
    }
}
```

---

## 🐛 Troubleshooting

### La cámara no se activa
1. ✅ Verifica que la URL sea HTTPS
2. ✅ Revisa los logs de `onPermissionRequest()`
3. ✅ Verifica que el permiso CAMERA esté en el manifest
4. ✅ Comprueba que el usuario haya aceptado el permiso

### Error: "getSupportedConstraints is not a function"
1. ✅ Inyecta el polyfill de MediaDevices
2. ✅ Verifica que se ejecute en `onPageStarted` y `onPageFinished`
3. ✅ Revisa la consola del WebView en logcat

### FileChooser no funciona
1. ✅ Implementa `onShowFileChooser()` en WebChromeClient
2. ✅ Configura FileProvider correctamente
3. ✅ Verifica permisos de almacenamiento

---

## 📚 Referencias

- [WebView Permissions](https://developer.android.com/reference/android/webkit/PermissionRequest)
- [getUserMedia API](https://developer.mozilla.org/en-US/docs/Web/API/MediaDevices/getUserMedia)
- [FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider)
- [Runtime Permissions](https://developer.android.com/training/permissions/requesting)

---


