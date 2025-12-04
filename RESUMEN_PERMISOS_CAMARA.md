# 📸 Resumen Rápido: Permisos de Cámara en WebView

## 🚀 Setup Básico en 5 Pasos

### 1️⃣ AndroidManifest.xml - Declarar Permisos
```xml
<!-- Permisos básicos -->
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.INTERNET" />

<!-- Hardware features (opcional) -->
<uses-feature android:name="android.hardware.camera" android:required="false" />
```

### 2️⃣ WebView Settings - Habilitar APIs
```kotlin
webView.settings.apply {
    javaScriptEnabled = true              // ✅ Obligatorio
    domStorageEnabled = true              // ✅ Obligatorio
    mediaPlaybackRequiresUserGesture = false  // ✅ Para cámara
}
```

### 3️⃣ Launcher de Permisos - Registrar
```kotlin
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
```

### 4️⃣ WebChromeClient - Interceptar Solicitudes
```kotlin
webView.webChromeClient = object : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest?) {
        request?.let { permRequest ->
            if (permRequest.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                // Verificar si ya tenemos el permiso
                if (ContextCompat.checkSelfPermission(
                        context, 
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    // Ya lo tenemos, conceder
                    permRequest.grant(permRequest.resources)
                } else {
                    // Solicitarlo
                    pendingPermissionRequest = permRequest
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }
}
```

---

## 📋 Checklist de Verificación

### AndroidManifest.xml
- [x] `<uses-permission android:name="android.permission.CAMERA" />`
- [x] `<uses-permission android:name="android.permission.INTERNET" />`
- [x] `<uses-feature android:name="android.hardware.camera" android:required="false" />`

### Código Kotlin
- [x] `settings.javaScriptEnabled = true`
- [x] `settings.domStorageEnabled = true`
- [x] `settings.mediaPlaybackRequiresUserGesture = false`
- [x] Variable `pendingPermissionRequest` declarada
- [x] `cameraPermissionLauncher` registrado
- [x] `webChromeClient.onPermissionRequest()` implementado
- [x] Verificación de `RESOURCE_VIDEO_CAPTURE`
- [x] Llamada a `permRequest.grant()` o `permRequest.deny()`

### Webapp
- [x] URL usa **HTTPS** (o localhost)
- [x] Código JavaScript llama a `navigator.mediaDevices.getUserMedia({ video: true })`

---

## 🔥 Código Mínimo Funcional

```kotlin
class CameraWebViewFragment : Fragment() {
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
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        webView.apply {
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

## 🐛 Solución de Problemas Comunes

| Problema | Causa | Solución |
|----------|-------|----------|
| Cámara no se activa | URL no es HTTPS | Usa `https://` o ngrok |
| Error "Permission denied" | Permiso no en manifest | Agrega `<uses-permission CAMERA>` |
| No aparece diálogo | `onPermissionRequest()` no implementado | Agrega WebChromeClient |
| "getSupportedConstraints is not a function" | API no soportada en WebView | Inyecta polyfill (ver doc completa) |

---

## 🎯 Test Rápido

Para probar si todo funciona, usa esta webapp de prueba:

```javascript
// test-camera.html
<!DOCTYPE html>
<html>
<head>
    <title>Test Cámara</title>
</head>
<body>
    <h1>Test de Cámara</h1>
    <video id="video" width="320" height="240" autoplay></video>
    <button onclick="startCamera()">Activar Cámara</button>
     
    <script>
        async function startCamera() {
            try {
                const stream = await navigator.mediaDevices.getUserMedia({ 
                    video: { facingMode: 'environment' } 
                });
                document.getElementById('video').srcObject = stream;
                console.log('✅ Cámara activada correctamente');
            } catch (error) {
                console.error('❌ Error:', error);
                alert('Error: ' + error.message);
            }
        }
    </script>
</body>
</html>
```

Sirve este archivo con HTTPS y cárgalo en tu WebView. Si funciona, deberías ver el video de la cámara.

---

## 📊 Flujo Visual

```
Usuario hace clic en botón de cámara en webapp
          ↓
Webapp llama: navigator.mediaDevices.getUserMedia()
          ↓
WebView dispara: onPermissionRequest()
          ↓
¿Android tiene permiso CAMERA?
   ↓ NO                    ↓ SÍ
Mostrar diálogo         permRequest.grant()
   ↓                         ↓
Usuario acepta/rechaza    Cámara activada ✅
   ↓
permRequest.grant() o deny()
```


Y agregar en `onPermissionRequest()`:
```kotlin
if (permRequest.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
    // Manejar permiso de micrófono
}
```

---

