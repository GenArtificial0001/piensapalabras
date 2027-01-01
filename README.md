# Piensapalabra

Juego de palabras contra reloj, sin dependencias en la parte web. Un solo código para la web y para Android.

- `docs/`: el juego (HTML, CSS y JavaScript). Lo publica GitHub Pages y es también lo que muestra la app.
- `android/`: la app, que agrega los grupos entre celulares cercanos.
- `.github/workflows/apk.yml`: compila la APK en cada cambio de `main` y la deja en **Releases**.

## Reglas

1. Una tarjeta al azar vale para toda la partida. Cambia cuando un jugador pierde, y cada tarjeta nueva la saca el siguiente jugador, que puede cambiarla hasta 3 veces antes de presionar una letra.
2. Hay 10 segundos para pensar. El reloj se frena recién al escribir dos letras y quedan 8 segundos para terminar la palabra.
3. El tiempo que tarda la IA no descuenta.
4. Se pierde por tiempo, por letra inicial incorrecta, por repetir una palabra o si el juez la rechaza.
5. Las letras usadas quedan en rojo hasta completar las 20.

## Configuración

El engranaje reúne grupo, jugadores de este celular (1 a 6), reglas, clave de Gemini y ayuda. En un grupo valen las reglas del anfitrión.

- Perder no saca a nadie del grupo. Solo se sale desde el engranaje, con confirmación, o cuando el anfitrión cierra el grupo.
- Al terminar, cualquiera reinicia y saca la tarjeta el siguiente jugador.
- Si se corta la conexión, el celular se reconecta solo y recupera su lugar.

## Web

En **Settings → Pages**, elegir **Deploy from a branch**, rama `main`, carpeta `/docs`.

## Android

Descargar `piensapalabra.apk` desde **Releases**, en cada celular. Uno crea el grupo y pasa el código; los demás se unen. Necesita Android 7 o superior con servicios de Google Play. En Android 12 o anterior también hay que tener la ubicación encendida.

`prueba.keystore` es una firma de prueba pública, para poder actualizar la app sin desinstalarla. Para publicar en Google Play hay que crear una firma propia y no subirla al repositorio.

## Juez de IA

Cada anfitrión pega su clave de [Gemini](https://aistudio.google.com/apikey) en las opciones del juego. Queda guardada solo en ese celular. **Nunca subir una clave al repositorio.** Sin clave o sin internet, el código controla la letra inicial y la mesa decide si la palabra vale.

Para probar grupos sin celulares, abrir el juego con `#prueba` al final de la dirección en dos pestañas del mismo navegador.
