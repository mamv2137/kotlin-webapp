# 📥 Guía: Descargar Archivos desde JavaScript en WebView

## 🎯 Descripción

Tu aplicación Android ahora tiene **dos métodos para descargar archivos**:

1. **DownloadManager** (automático) - Para enlaces de descarga normales
2. **JavaScript Interface** (manual) - Para archivos generados en JavaScript (Base64)

---

## 🔧 Método 1: DownloadManager (Automático)

### Cuándo usar
- Enlaces directos a archivos (`<a href="archivo.pdf" download>`)
- Descargas desde URLs
- No requiere código JavaScript adicional

### Cómo funciona
Simplemente en tu webapp:
```html
<a href="https://ejemplo.com/recibo.pdf" download="recibo.pdf">
  Descargar Recibo
</a>
```

El WebView interceptará automáticamente la descarga y la guardará en la carpeta Descargas.

---

## 🚀 Método 2: JavaScript Interface (Para Base64)

### Cuándo usar
- Archivos generados dinámicamente en JavaScript
- PDFs creados con librerías como jsPDF
- Imágenes convertidas a Base64
- Cualquier archivo que tengas en memoria como Base64

### API Disponible

#### `window.Android.downloadFile(base64Data, filename, mimeType)`

**Parámetros:**
- `base64Data` (string): El archivo en Base64
  - Puede incluir el prefijo data URL: `data:application/pdf;base64,JVBERi0...`
  - O solo el Base64: `JVBERi0...`
- `filename` (string): Nombre del archivo a guardar
- `mimeType` (string): Tipo MIME del archivo

**Tipos MIME Comunes:**
- PDF: `application/pdf`
- PNG: `image/png`
- JPEG: `image/jpeg`
- TXT: `text/plain`
- JSON: `application/json`
- CSV: `text/csv`

---

## 💻 Ejemplos de Uso

### Ejemplo 1: Descargar PDF Generado con jsPDF

```javascript
// Importar jsPDF
import { jsPDF } from 'jspdf';

function descargarRecibo() {
  // Crear el PDF
  const doc = new jsPDF();
  doc.text('Recibo de Pago', 20, 20);
  doc.text('Monto: $100', 20, 30);
  doc.text('Fecha: ' + new Date().toLocaleDateString(), 20, 40);
  
  // Obtener el PDF como Base64
  const pdfBase64 = doc.output('dataurlstring'); // Incluye el prefijo data:
  
  // Descargar usando Android Interface
  if (window.Android && window.Android.downloadFile) {
    window.Android.downloadFile(
      pdfBase64,
      `recibo_${Date.now()}.pdf`,
      'application/pdf'
    );
    console.log('✅ Descarga iniciada en Android');
  } else {
    // Fallback para navegadores web
    const link = document.createElement('a');
    link.href = pdfBase64;
    link.download = `recibo_${Date.now()}.pdf`;
    link.click();
    console.log('⚠️ Descarga en navegador web');
  }
}

// Llamar la función desde un botón
document.getElementById('btnDescargar').addEventListener('click', descargarRecibo);
```

### Ejemplo 2: Descargar Imagen Canvas como PNG

```javascript
function descargarCanvas() {
  const canvas = document.getElementById('miCanvas');
  
  // Convertir canvas a Base64
  const imageBase64 = canvas.toDataURL('image/png'); // data:image/png;base64,...
  
  // Descargar
  if (window.Android && window.Android.downloadFile) {
    window.Android.downloadFile(
      imageBase64,
      'imagen.png',
      'image/png'
    );
  }
}
```

### Ejemplo 3: Descargar JSON Generado

```javascript
function descargarDatos() {
  const datos = {
    usuario: 'Juan Pérez',
    monto: 1500,
    fecha: new Date().toISOString()
  };
  
  // Convertir a JSON string
  const jsonString = JSON.stringify(datos, null, 2);
  
  // Convertir a Base64
  const base64 = btoa(jsonString);
  
  // Descargar
  if (window.Android && window.Android.downloadFile) {
    window.Android.downloadFile(
      base64,
      'datos.json',
      'application/json'
    );
  }
}
```

### Ejemplo 4: Descargar desde Blob/File

```javascript
async function descargarArchivo(blob, filename, mimeType) {
  // Convertir Blob a Base64
  const base64 = await blobToBase64(blob);
  
  // Descargar
  if (window.Android && window.Android.downloadFile) {
    window.Android.downloadFile(
      base64,
      filename,
      mimeType
    );
  }
}

// Función helper para convertir Blob a Base64
function blobToBase64(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => resolve(reader.result);
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}

// Uso
const miBlob = new Blob(['Contenido del archivo'], { type: 'text/plain' });
descargarArchivo(miBlob, 'archivo.txt', 'text/plain');
```

### Ejemplo 5: Componente React para Descargar Recibo

```jsx
import React from 'react';
import { jsPDF } from 'jspdf';

const BotonDescargarRecibo = ({ transaccion }) => {
  const descargarRecibo = () => {
    try {
      // Crear PDF
      const doc = new jsPDF();
      
      // Agregar contenido
      doc.setFontSize(20);
      doc.text('Recibo de Pago', 20, 20);
      
      doc.setFontSize(12);
      doc.text(`Transacción ID: ${transaccion.id}`, 20, 40);
      doc.text(`Monto: $${transaccion.monto}`, 20, 50);
      doc.text(`Fecha: ${new Date(transaccion.fecha).toLocaleDateString()}`, 20, 60);
      doc.text(`Servicio: ${transaccion.servicio}`, 20, 70);
      
      // Obtener Base64
      const pdfBase64 = doc.output('dataurlstring');
      
      // Descargar en Android o navegador
      if (window.Android && window.Android.downloadFile) {
        window.Android.downloadFile(
          pdfBase64,
          `recibo_${transaccion.id}.pdf`,
          'application/pdf'
        );
        console.log('Recibo descargado en Android');
      } else {
        // Fallback para navegador
        const link = document.createElement('a');
        link.href = pdfBase64;
        link.download = `recibo_${transaccion.id}.pdf`;
        link.click();
        console.log('Recibo descargado en navegador');
      }
    } catch (error) {
      console.error('Error al descargar recibo:', error);
      alert('Error al generar el recibo');
    }
  };

  return (
    <button 
      onClick={descargarRecibo}
      className="btn-descargar"
    >
      📥 Descargar Recibo
    </button>
  );
};

export default BotonDescargarRecibo;
```

---

## 🔍 Verificar que la Interface está Disponible

### Método de Detección

```javascript
// Detectar si estamos en la app Android
function isAndroidApp() {
  return typeof window.Android !== 'undefined' && 
         typeof window.Android.downloadFile === 'function';
}

// Usar
if (isAndroidApp()) {
  console.log('✅ Corriendo en app Android');
  // Usar Android Interface
} else {
  console.log('⚠️ Corriendo en navegador web');
  // Usar fallback
}
```

### Test de la Interface

```javascript
// Verificar que funciona
if (window.Android && window.Android.testInterface) {
  const result = window.Android.testInterface();
  console.log('Test result:', result);
  // Debería mostrar: "Android Interface funcionando correctamente"
}
```

---

## 📊 Comparación de Métodos

| Característica | DownloadManager | JavaScript Interface |
|----------------|-----------------|---------------------|
| Archivos desde URL | ✅ Sí | ❌ No |
| Archivos Base64 | ❌ No | ✅ Sí |
| Archivos generados en JS | ❌ No | ✅ Sí |
| Código JS requerido | ❌ No | ✅ Sí |
| Notificación automática | ✅ Sí | ✅ Sí |
| Ubicación | Descargas | Descargas |

---

## ⚡ Best Practices

### 1. Siempre Verifica la Disponibilidad

```javascript
function descargarSeguro(base64, filename, mimeType) {
  if (window.Android && typeof window.Android.downloadFile === 'function') {
    window.Android.downloadFile(base64, filename, mimeType);
    return true;
  } else {
    console.warn('Android Interface no disponible');
    return false;
  }
}
```

### 2. Manejo de Errores

```javascript
function descargarConManejo(base64, filename, mimeType) {
  try {
    if (!base64 || !filename || !mimeType) {
      throw new Error('Parámetros incompletos');
    }
    
    if (window.Android && window.Android.downloadFile) {
      window.Android.downloadFile(base64, filename, mimeType);
      console.log('Descarga exitosa');
    } else {
      throw new Error('Interface Android no disponible');
    }
  } catch (error) {
    console.error('Error en descarga:', error);
    alert(`Error: ${error.message}`);
  }
}
```

### 3. Nombres de Archivo Únicos

```javascript
function generarNombreUnico(base) {
  const timestamp = Date.now();
  const random = Math.floor(Math.random() * 1000);
  return `${base}_${timestamp}_${random}.pdf`;
}

// Uso
const filename = generarNombreUnico('recibo');
// Resultado: recibo_1701234567890_456.pdf
```

### 4. Validar Base64

```javascript
function isValidBase64(str) {
  try {
    // Remover prefijo data URL si existe
    const base64 = str.includes(',') ? str.split(',')[1] : str;
    
    // Intentar decodificar
    atob(base64);
    return true;
  } catch (e) {
    return false;
  }
}

// Uso
if (isValidBase64(pdfBase64)) {
  window.Android.downloadFile(pdfBase64, 'archivo.pdf', 'application/pdf');
} else {
  console.error('Base64 inválido');
}
```

---

## 🐛 Troubleshooting

### Error: "window.Android is undefined"

**Causa:** No estás corriendo en la app Android o el interface no se registró.

**Solución:**
```javascript
// Siempre verificar primero
if (window.Android) {
  // Usar interface
} else {
  // Fallback para navegador web
}
```

### Error: "Illegal character in Base64"

**Causa:** El string Base64 contiene caracteres inválidos.

**Solución:**
```javascript
// Remover espacios y saltos de línea
const cleanBase64 = base64String.replace(/\s/g, '');

// O remover el prefijo data URL
const pureBase64 = base64String.split(',')[1];
```

### El archivo se descarga vacío

**Causa:** El Base64 está corrupto o vacío.

**Solución:**
```javascript
// Verificar que no esté vacío
if (!base64Data || base64Data.length === 0) {
  console.error('Base64 vacío');
  return;
}

// Verificar tamaño mínimo
const minSize = 100; // bytes
const estimatedSize = (base64Data.length * 3) / 4;
if (estimatedSize < minSize) {
  console.warn('Archivo muy pequeño, posiblemente corrupto');
}
```

---

## 📱 Logs en Android

Cuando uses la interface, verás logs detallados en Logcat:

```
D/WebAppInterface: ═══════════════════════════════════════════
D/WebAppInterface: DESCARGA INICIADA VÍA JAVASCRIPT INTERFACE
D/WebAppInterface: Filename: recibo.pdf
D/WebAppInterface: MIME Type: application/pdf
D/WebAppInterface: Base64 length: 12345 chars
D/WebAppInterface: Bytes decodificados: 8956 bytes
D/WebAppInterface: ✅ Archivo guardado exitosamente
D/WebAppInterface: ═══════════════════════════════════════════
```

Usa el filtro `WebAppInterface` en Logcat para ver solo estos logs.

---

## 🎯 Resumen Rápido

**Para descargar un recibo en tu webapp:**

```javascript
// 1. Generar el PDF
const doc = new jsPDF();
doc.text('Recibo', 20, 20);

// 2. Convertir a Base64
const pdfBase64 = doc.output('dataurlstring');

// 3. Descargar
window.Android.downloadFile(
  pdfBase64,
  'recibo.pdf',
  'application/pdf'
);
```

**¡Eso es todo!** 🎉

El archivo se guardará automáticamente en la carpeta **Descargas** del teléfono y el usuario recibirá una notificación.

---

**Ver también:**
- `DOCUMENTACION_CAMARA_WEBVIEW.md` - Documentación completa de WebView
- `RESUMEN_PERMISOS_CAMARA.md` - Guía rápida de permisos

