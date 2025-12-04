package com.example.testapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.testapp.databinding.FragmentSecondBinding
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

// Data classes para la petición y respuesta del login
data class LoginRequest(
    val clientUsername: String,
    val password: String,
    val userId: String
)

data class LoginResponse(
    @SerializedName("accessToken")
    val accessToken: String?,
    @SerializedName("refreshToken")
    val refreshToken: String?,
    @SerializedName("expiresIn")
    val expiresIn: Int?,
    @SerializedName("tokenType")
    val tokenType: String?
)

/**
 * A simple [Fragment] subclass as the second destination in the navigation.
 */
class SecondFragment : Fragment() {

    private var _binding: FragmentSecondBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!
    
    private val gson = Gson()
    
    // Variable para almacenar la solicitud de permisos del WebView
    private var pendingPermissionRequest: PermissionRequest? = null
    
    // Variables para el file chooser (input type="file")
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraPhotoUri: Uri? = null
    
    // Launcher para solicitar permisos de cámara
    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Log.d("SecondFragment", "Permiso de cámara concedido")
            // Conceder el permiso al WebView
            pendingPermissionRequest?.grant(pendingPermissionRequest?.resources)
        } else {
            Log.e("SecondFragment", "Permiso de cámara denegado")
            // Denegar el permiso al WebView
            pendingPermissionRequest?.deny()
            Snackbar.make(
                binding.root,
                "Permiso de cámara denegado. La webapp no podrá usar la cámara.",
                Snackbar.LENGTH_LONG
            ).show()
        }
        pendingPermissionRequest = null
    }
    
    // Variables para manejar descargas pendientes
    private var pendingDownloadUrl: String? = null
    private var pendingDownloadUserAgent: String? = null
    private var pendingDownloadContentDisposition: String? = null
    private var pendingDownloadMimetype: String? = null
    
    // Launcher para solicitar permisos de almacenamiento (para Android < 13)
    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Log.d("SecondFragment", "Permiso de almacenamiento concedido")
            // Proceder con la descarga pendiente
            pendingDownloadUrl?.let { url ->
                startDownload(url, pendingDownloadUserAgent, pendingDownloadContentDisposition, pendingDownloadMimetype)
            }
        } else {
            Log.e("SecondFragment", "Permiso de almacenamiento denegado")
            Snackbar.make(
                binding.root,
                "Permiso de almacenamiento denegado. No se puede descargar el archivo.",
                Snackbar.LENGTH_LONG
            ).show()
        }
        // Limpiar variables pendientes
        pendingDownloadUrl = null
        pendingDownloadUserAgent = null
        pendingDownloadContentDisposition = null
        pendingDownloadMimetype = null
    }
    
    // Launcher para capturar imágenes desde la cámara o galería
    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val resultUris = if (result.data?.data != null) {
            // Archivo seleccionado desde galería
            arrayOf(result.data?.data!!)
        } else if (cameraPhotoUri != null) {
            // Foto capturada desde cámara
            arrayOf(cameraPhotoUri!!)
        } else {
            null
        }
        
        filePathCallback?.onReceiveValue(resultUris)
        filePathCallback = null
        cameraPhotoUri = null
    }
    
    // Configuración de la webapp (valores cargados desde local.properties via BuildConfig)
    // Los datos sensibles NO están hardcodeados en el código fuente
    // Ver local.properties para configurar las credenciales
    private val LOGIN_URL = BuildConfig.WEBAPP_LOGIN_URL
    private val API_KEY = BuildConfig.WEBAPP_API_KEY
    private val WEBAPP_BASE_URL = BuildConfig.WEBAPP_BASE_URL
    private val CLIENT_USERNAME = BuildConfig.WEBAPP_CLIENT_USERNAME
    private val PASSWORD = BuildConfig.WEBAPP_PASSWORD
    private val USER_ID = BuildConfig.WEBAPP_USER_ID

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentSecondBinding.inflate(inflater, container, false)
        return binding.root

    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Primero hacer login y luego configurar el WebView
        performLoginAndLoadWebView()
    }
    
    private fun performLoginAndLoadWebView() {
        // Mostrar un indicador de carga (opcional)
        Log.d("SecondFragment", "=== performLoginAndLoadWebView iniciado ===")
        Snackbar.make(binding.root, "Autenticando...", Snackbar.LENGTH_SHORT).show()
        
        lifecycleScope.launch {
            try {
                Log.d("SecondFragment", "Iniciando coroutine de login...")
                val accessToken = performLogin()
                
                if (accessToken != null && accessToken.isNotEmpty()) {
                    // Login exitoso, configurar y cargar el WebView
                    Log.d("SecondFragment", "Token obtenido exitosamente, cargando WebView...")
                    withContext(Dispatchers.Main) {
                        setupWebView(accessToken)
                        Snackbar.make(binding.root, "Autenticación exitosa", Snackbar.LENGTH_SHORT).show()
                    }
                } else {
                    // Login falló
                    Log.e("SecondFragment", "Login falló: token vacío o nulo")
                    withContext(Dispatchers.Main) {
                        Snackbar.make(
                            binding.root, 
                            "Error en la autenticación. No se recibió token.",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: java.net.SocketException) {
                Log.e("SecondFragment", "SocketException: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Snackbar.make(
                        binding.root,
                        "Error de conexión: ${e.message}. Verifica permisos y red.",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            } catch (e: SecurityException) {
                Log.e("SecondFragment", "SecurityException: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Snackbar.make(
                        binding.root,
                        "Error de seguridad: ${e.message}. Verifica permisos.",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("SecondFragment", "Exception general: ${e.javaClass.simpleName}", e)
                Log.e("SecondFragment", "Mensaje: ${e.message}")
                withContext(Dispatchers.Main) {
                    Snackbar.make(
                        binding.root,
                        "Error: ${e.javaClass.simpleName}: ${e.message}",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
    
    private suspend fun performLogin(): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            Log.d("SecondFragment", "=== Iniciando login ===")
            
            // Crear el body del request
            val loginRequest = LoginRequest(
                clientUsername = CLIENT_USERNAME,
                password = PASSWORD,
                userId = USER_ID
            )
            val jsonBody = gson.toJson(loginRequest)
            Log.d("SecondFragment", "Login request body: $jsonBody")
            Log.d("SecondFragment", "Login URL: $LOGIN_URL")
            
            // Crear la conexión
            val url = URL(LOGIN_URL)
            connection = url.openConnection() as HttpURLConnection
            
            // Configurar el request
            connection.requestMethod = "POST"
            connection.setRequestProperty("x-api-key", API_KEY)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.doOutput = true
            connection.doInput = true
            connection.connectTimeout = 30000 // 30 segundos
            connection.readTimeout = 30000
            
            Log.d("SecondFragment", "Headers configurados correctamente")
            
            // Enviar el body
            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            
            Log.d("SecondFragment", "Request enviado, esperando respuesta...")
            
            // Leer la respuesta
            val responseCode = connection.responseCode
            Log.d("SecondFragment", "Response code: $responseCode")
            
            val responseBody = if (responseCode in 200..299) {
                BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
                    reader.readText()
                }
            } else {
                BufferedReader(InputStreamReader(connection.errorStream)).use { reader ->
                    reader.readText()
                }
            }
            
            Log.d("SecondFragment", "Response body: $responseBody")
            
            if (responseCode in 200..299 && responseBody.isNotEmpty()) {
                val loginResponse = gson.fromJson(responseBody, LoginResponse::class.java)
                Log.d("SecondFragment", "Access token obtenido: ${loginResponse.accessToken}")
                loginResponse.accessToken
            } else {
                Log.e("SecondFragment", "Login failed: $responseCode - $responseBody")
                null
            }
        } catch (e: Exception) {
            Log.e("SecondFragment", "Exception during login: ${e.javaClass.simpleName}", e)
            Log.e("SecondFragment", "Error message: ${e.message}")
            Log.e("SecondFragment", "Stack trace: ${e.stackTraceToString()}")
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(accessToken: String) {
        binding.webView.apply {
            // Configurar el listener para descargas
            setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                Log.d("WebView", "Descarga iniciada:")
                Log.d("WebView", "URL: $url")
                Log.d("WebView", "User Agent: $userAgent")
                Log.d("WebView", "Content Disposition: $contentDisposition")
                Log.d("WebView", "Mimetype: $mimetype")
                Log.d("WebView", "Content Length: $contentLength")
                
                // Verificar permisos y descargar
                handleDownload(url, userAgent, contentDisposition, mimetype)
            }
            
            // Obtener y mostrar la versión del WebView
            try {
                val webViewPackageInfo = WebView.getCurrentWebViewPackage()
                webViewPackageInfo?.let { packageInfo ->
                    Log.d("WebView", "═══════════════════════════════════════════")
                    Log.d("WebView", "INFORMACIÓN DEL WEBVIEW:")
                    Log.d("WebView", "  - Nombre del paquete: ${packageInfo.packageName}")
                    Log.d("WebView", "  - Versión: ${packageInfo.versionName}")
                    Log.d("WebView", "  - Código de versión: ${packageInfo.versionCode}")
                    Log.d("WebView", "═══════════════════════════════════════════")
                } ?: run {
                    Log.w("WebView", "No se pudo obtener información del paquete WebView")
                }
            } catch (e: Exception) {
                Log.e("WebView", "Error al obtener versión del WebView", e)
            }
            
            // CRÍTICO: Agregar JavaScript Interface para descargas
            // Permite que JavaScript llame a métodos nativos de Android
            addJavascriptInterface(
                WebAppInterface(requireContext()),
                "Android"
            )
            Log.d("WebView", "JavaScript Interface 'Android' registrada correctamente")
            
            // Habilitar JavaScript (necesario para la mayoría de webapps modernas)
            settings.javaScriptEnabled = true
            
            // Habilitar zoom
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            
            // Habilitar almacenamiento DOM
            settings.domStorageEnabled = true
            
            // Habilitar almacenamiento de base de datos
            settings.databaseEnabled = true
            
            // Mejorar el renderizado
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            
            // Habilitar soporte para contenido mixto (HTTP y HTTPS)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            
            // Configurar User Agent personalizado para evitar bloqueos
            settings.userAgentString = settings.userAgentString + " MobileApp"
            
            // Habilitar caché
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            
            // Permitir acceso a archivos
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            
            // Configuraciones adicionales para media capture
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = true
            
            // Habilitar acceso a APIs de medios (necesario para getUserMedia y MediaDevices)
            settings.setGeolocationEnabled(true)
            
            // Configurar User Agent más completo para soportar MediaDevices API
            val customUserAgent = settings.userAgentString.replace("Mobile", "Mobile Chrome/120.0.0.0")
            settings.userAgentString = customUserAgent
            
            Log.d("WebView", "User Agent configurado: ${settings.userAgentString}")
            
            // Configurar el WebViewClient para manejar la navegación dentro del WebView
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    // Retornar false para que el WebView maneje la navegación
                    return false
                }
                
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    Log.d("WebView", "Cargando: $url")
                    
                    // Inyectar polyfill temprano
                    injectMediaDevicesPolyfill(view)
                }
                
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    Log.d("WebView", "Carga completa: $url")
                    
                    // Inyectar polyfill para MediaDevices.getSupportedConstraints
                    injectMediaDevicesPolyfill(view)
                }
                
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    Log.e("WebView", "Error: ${error?.description}, Code: ${error?.errorCode}")
                    
                    // Mostrar mensaje de error al usuario
                    view?.let {
                        Snackbar.make(
                            binding.root,
                            "Error al cargar la página: ${error?.description}",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }
            }
            
            // Configurar WebChromeClient para manejar permisos de cámara, micrófono y file chooser
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    Log.d("WebView", "Permiso solicitado: ${request?.resources?.joinToString()}")
                    
                    request?.let { permRequest ->
                        // Verificar si se solicita acceso a la cámara
                        if (permRequest.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                            // Verificar si ya tenemos el permiso de cámara
                            context?.let { ctx ->
                                if (ContextCompat.checkSelfPermission(
                                        ctx,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    // Ya tenemos el permiso, concederlo al WebView
                                    Log.d("WebView", "Permiso de cámara ya concedido, otorgando acceso al WebView")
                                    permRequest.grant(permRequest.resources)
                                } else {
                                    // Solicitar el permiso al usuario
                                    Log.d("WebView", "Solicitando permiso de cámara al usuario")
                                    pendingPermissionRequest = permRequest
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        } else {
                            // Otros permisos (como micrófono) se conceden directamente
                            permRequest.grant(permRequest.resources)
                        }
                    }
                }
                
                // Manejar file chooser para <input type="file">
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    Log.d("WebView", "File chooser solicitado")
                    
                    // Cancelar cualquier callback pendiente
                    this@SecondFragment.filePathCallback?.onReceiveValue(null)
                    this@SecondFragment.filePathCallback = filePathCallback
                    
                    try {
                        val acceptTypes = fileChooserParams?.acceptTypes
                        val captureEnabled = fileChooserParams?.isCaptureEnabled ?: false
                        
                        Log.d("WebView", "Accept types: ${acceptTypes?.joinToString()}")
                        Log.d("WebView", "Capture enabled: $captureEnabled")
                        
                        val intents = mutableListOf<Intent>()
                        
                        // Intent para capturar foto directamente con la cámara
                        if (captureEnabled || acceptTypes?.any { it.contains("image") } == true) {
                            val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                            if (cameraIntent.resolveActivity(requireActivity().packageManager) != null) {
                                // Crear archivo temporal para la foto
                                val photoFile = createImageFile()
                                photoFile?.let { file ->
                                    cameraPhotoUri = FileProvider.getUriForFile(
                                        requireContext(),
                                        "${requireContext().packageName}.fileprovider",
                                        file
                                    )
                                    cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraPhotoUri)
                                    intents.add(cameraIntent)
                                }
                            }
                        }
                        
                        // Intent para seleccionar archivo desde galería
                        val galleryIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = if (acceptTypes != null && acceptTypes.isNotEmpty()) {
                                acceptTypes[0]
                            } else {
                                "image/*"
                            }
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        
                        // Crear chooser con ambas opciones
                        val chooserIntent = Intent.createChooser(galleryIntent, "Seleccionar imagen")
                        if (intents.isNotEmpty()) {
                            chooserIntent.putExtra(
                                Intent.EXTRA_INITIAL_INTENTS,
                                intents.toTypedArray()
                            )
                        }
                        
                        fileChooserLauncher.launch(chooserIntent)
                        return true
                        
                    } catch (e: Exception) {
                        Log.e("WebView", "Error al abrir file chooser", e)
                        this@SecondFragment.filePathCallback?.onReceiveValue(null)
                        this@SecondFragment.filePathCallback = null
                        return false
                    }
                }
            }
            
            // Construir la URL con los query parameters
            val webAppUrl = "$WEBAPP_BASE_URL?user_id=$USER_ID&token=$accessToken"
            
            // Log detallado de la URL completa del WebView
            Log.d("WebView", "═══════════════════════════════════════════")
            Log.d("WebView", "URL COMPLETA DEL WEBVIEW:")
            Log.d("WebView", webAppUrl)
            Log.d("WebView", "═══════════════════════════════════════════")
            Log.d("WebView", "Detalles:")
            Log.d("WebView", "  - Base URL: $WEBAPP_BASE_URL")
            Log.d("WebView", "  - User ID: $USER_ID")
            Log.d("WebView", "  - Token: ${accessToken.take(20)}...${accessToken.takeLast(10)}")
            Log.d("WebView", "═══════════════════════════════════════════")
            
            // Cargar la URL de tu webapp con el token
            loadUrl(webAppUrl)
        }
    }

    /**
     * Inyecta un polyfill para MediaDevices.getSupportedConstraints
     * que es necesario para librerías de escaneo de códigos de barras
     */
    private fun injectMediaDevicesPolyfill(webView: WebView?) {
        val polyfillScript = """
            (function() {
                console.log('Inyectando polyfill para MediaDevices...');
                
                if (navigator.mediaDevices && !navigator.mediaDevices.getSupportedConstraints) {
                    console.log('getSupportedConstraints no existe, creando polyfill...');
                    
                    navigator.mediaDevices.getSupportedConstraints = function() {
                        return {
                            aspectRatio: true,
                            autoGainControl: true,
                            brightness: true,
                            channelCount: true,
                            colorTemperature: true,
                            contrast: true,
                            deviceId: true,
                            echoCancellation: true,
                            exposureCompensation: true,
                            exposureMode: true,
                            exposureTime: true,
                            facingMode: true,
                            focusDistance: true,
                            focusMode: true,
                            frameRate: true,
                            groupId: true,
                            height: true,
                            iso: true,
                            latency: true,
                            noiseSuppression: true,
                            pan: true,
                            pointsOfInterest: true,
                            sampleRate: true,
                            sampleSize: true,
                            saturation: true,
                            sharpness: true,
                            tilt: true,
                            torch: true,
                            volume: true,
                            whiteBalanceMode: true,
                            width: true,
                            zoom: true
                        };
                    };
                    
                    console.log('Polyfill de getSupportedConstraints instalado correctamente');
                } else if (navigator.mediaDevices && navigator.mediaDevices.getSupportedConstraints) {
                    console.log('getSupportedConstraints ya existe, no se necesita polyfill');
                } else {
                    console.warn('navigator.mediaDevices no está disponible');
                }
            })();
        """.trimIndent()
        
        try {
            webView?.evaluateJavascript(polyfillScript) { result ->
                Log.d("WebView", "Polyfill de MediaDevices inyectado. Resultado: $result")
            }
        } catch (e: Exception) {
            Log.e("WebView", "Error al inyectar polyfill de MediaDevices", e)
        }
    }
    
    private fun createImageFile(): File? {
        return try {
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val imageFileName = "JPEG_${timeStamp}_"
            val storageDir = requireContext().getExternalFilesDir(null)
            File.createTempFile(imageFileName, ".jpg", storageDir).also {
                Log.d("WebView", "Archivo de imagen creado: ${it.absolutePath}")
            }
        } catch (e: Exception) {
            Log.e("WebView", "Error al crear archivo de imagen", e)
            null
        }
    }
    
    /**
     * Maneja la solicitud de descarga verificando permisos
     */
    private fun handleDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?
    ) {
        // Para Android 10 (API 29) y superior, no necesitamos permisos de almacenamiento
        // ya que usamos scoped storage con DownloadManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Log.d("WebView", "Android 10+: descargando sin solicitar permisos")
            startDownload(url, userAgent, contentDisposition, mimetype)
        } else {
            // Para Android 9 (API 28) e inferior, necesitamos permisos de almacenamiento
            context?.let { ctx ->
                if (ContextCompat.checkSelfPermission(
                        ctx,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    Log.d("WebView", "Permiso de almacenamiento ya concedido")
                    startDownload(url, userAgent, contentDisposition, mimetype)
                } else {
                    Log.d("WebView", "Solicitando permiso de almacenamiento")
                    // Guardar la información de descarga pendiente
                    pendingDownloadUrl = url
                    pendingDownloadUserAgent = userAgent
                    pendingDownloadContentDisposition = contentDisposition
                    pendingDownloadMimetype = mimetype
                    // Solicitar permiso
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
    }
    
    /**
     * Inicia la descarga del archivo usando DownloadManager
     */
    private fun startDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?
    ) {
        try {
            // Obtener el nombre del archivo desde contentDisposition o URL
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
            Log.d("WebView", "Descargando archivo: $fileName")
            
            // Crear la solicitud de descarga
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                // Permitir tipos de red para la descarga
                setAllowedNetworkTypes(
                    DownloadManager.Request.NETWORK_WIFI or 
                    DownloadManager.Request.NETWORK_MOBILE
                )
                
                // Permitir descarga con roaming
                setAllowedOverRoaming(true)
                
                // Establecer el título de la notificación
                setTitle("Descargando recibo")
                setDescription("Descargando $fileName")
                
                // Configurar User Agent si está disponible
                userAgent?.let { addRequestHeader("User-Agent", it) }
                
                // Obtener cookies si las hay
                val cookies = CookieManager.getInstance().getCookie(url)
                cookies?.let { addRequestHeader("Cookie", it) }
                
                // Mostrar notificación durante la descarga
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                
                // Establecer el destino de la descarga en la carpeta de Descargas pública
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                
                // Establecer el tipo MIME
                setMimeType(mimetype)
            }
            
            // Obtener el DownloadManager y encolar la descarga
            val downloadManager = requireContext().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = downloadManager.enqueue(request)
            
            Log.d("WebView", "Descarga encolada con ID: $downloadId")
            
            // Mostrar mensaje al usuario
            Snackbar.make(
                binding.root,
                "Descargando recibo en la carpeta de Descargas",
                Snackbar.LENGTH_LONG
            ).show()
            
        } catch (e: Exception) {
            Log.e("WebView", "Error al iniciar la descarga", e)
            Snackbar.make(
                binding.root,
                "Error al descargar el archivo: ${e.message}",
                Snackbar.LENGTH_LONG
            ).show()
        }
    }
    
    /**
     * JavaScript Interface para comunicación entre WebView y Android
     * Esta clase permite que JavaScript llame a métodos nativos de Android para descargas
     * 
     * Uso desde JavaScript en la webapp:
     * window.Android.downloadFile(base64Data, "recibo.pdf", "application/pdf")
     */
    inner class WebAppInterface(private val context: Context) {
        
        /**
         * Método llamado desde JavaScript para descargar archivos
         * 
         * @param base64Data El archivo en formato Base64 (puede incluir o no el prefijo data:)
         * @param filename Nombre del archivo a guardar
         * @param mimeType Tipo MIME del archivo (ej: application/pdf, image/png)
         * 
         * Ejemplo de uso en JavaScript:
         * ```javascript
         * // Opción 1: Con prefijo data URL
         * window.Android.downloadFile(
         *     "data:application/pdf;base64,JVBERi0xLjQK...", 
         *     "recibo.pdf", 
         *     "application/pdf"
         * );
         * 
         * // Opción 2: Solo base64
         * window.Android.downloadFile(
         *     "JVBERi0xLjQK...", 
         *     "recibo.pdf", 
         *     "application/pdf"
         * );
         * ```
         */
        @JavascriptInterface
        fun downloadFile(base64Data: String, filename: String, mimeType: String) {
            try {
                Log.d("WebAppInterface", "═══════════════════════════════════════════")
                Log.d("WebAppInterface", "DESCARGA INICIADA VÍA JAVASCRIPT INTERFACE")
                Log.d("WebAppInterface", "Filename: $filename")
                Log.d("WebAppInterface", "MIME Type: $mimeType")
                Log.d("WebAppInterface", "Base64 length: ${base64Data.length} chars")
                
                // Remover el prefijo data URL si existe (data:application/pdf;base64,...)
                val base64String = if (base64Data.contains(",")) {
                    val parts = base64Data.split(",")
                    Log.d("WebAppInterface", "Removiendo prefijo data URL: ${parts[0]}")
                    parts[1]
                } else {
                    base64Data
                }
                
                // Decodificar base64 a bytes
                val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
                Log.d("WebAppInterface", "Bytes decodificados: ${decodedBytes.size} bytes")
                
                // Obtener directorio de descargas público
                val downloadsDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                
                // Crear el directorio si no existe
                if (!downloadsDir.exists()) {
                    val created = downloadsDir.mkdirs()
                    Log.d("WebAppInterface", "Directorio de descargas creado: $created")
                }
                
                // Crear archivo en el directorio de descargas
                val file = File(downloadsDir, filename)
                Log.d("WebAppInterface", "Ruta del archivo: ${file.absolutePath}")
                
                // Escribir bytes al archivo
                java.io.FileOutputStream(file).use { fos ->
                    fos.write(decodedBytes)
                    fos.flush()
                }
                
                Log.d("WebAppInterface", "✅ Archivo guardado exitosamente")
                Log.d("WebAppInterface", "═══════════════════════════════════════════")
                
                // Escanear el archivo para que aparezca inmediatamente en Descargas
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf(mimeType)
                ) { path, uri ->
                    Log.d("WebAppInterface", "Archivo escaneado: $path -> $uri")
                }
                
                // Notificar al usuario en el hilo principal
                (context as? Activity)?.runOnUiThread {
                    Toast.makeText(
                        context,
                        "✅ Archivo descargado: $filename\nUbicación: Descargas",
                        Toast.LENGTH_LONG
                    ).show()
                    
                    Snackbar.make(
                        binding.root,
                        "Recibo descargado exitosamente",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
                
            } catch (e: IllegalArgumentException) {
                Log.e("WebAppInterface", "Error: Base64 inválido", e)
                (context as? Activity)?.runOnUiThread {
                    Toast.makeText(
                        context,
                        "❌ Error: El archivo no está en formato Base64 válido",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("WebAppInterface", "Error descargando archivo", e)
                Log.e("WebAppInterface", "Stack trace: ${e.stackTraceToString()}")
                (context as? Activity)?.runOnUiThread {
                    Toast.makeText(
                        context,
                        "❌ Error al descargar: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        
        /**
         * Método para verificar si la interface está funcionando
         * Útil para debugging desde JavaScript
         */
        @JavascriptInterface
        fun testInterface(): String {
            Log.d("WebAppInterface", "Test interface llamado desde JavaScript")
            return "Android Interface funcionando correctamente"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Limpiar callbacks pendientes
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        // Limpiar el WebView para evitar memory leaks
        binding.webView.destroy()
        _binding = null
    }
}