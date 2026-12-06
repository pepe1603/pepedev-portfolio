export default defineAppConfig({
  ui: {
    // ======================================================================
    // COLOR DE MARCA
    // Este es el unico lugar donde se cambia el color de identidad.
    // Acepta cualquier color de Tailwind: red, blue, emerald, amber, violet...
    // El tema claro usa el shade 500 y el oscuro el 400 de forma automatica.
    //
    // Si necesitas un color que no existe en Tailwind, declaralo en
    // app/assets/css/main.css con @theme static y usalo aqui por su nombre.
    //
    // secondary y neutral son los tonos de apoyo. Cambiarlos es opcional.
    // ======================================================================
    colors: {
      primary: 'red',
      secondary: 'zinc',
      neutral: 'zinc'
    },
    // El body del panel es flex-col con scroll. UAlert y UCard llevan
    // overflow-hidden, así que su min-height automático es 0 y, si el contenido
    // pasa de alto, se COMPRIMÍAN recortando su texto en vez de dejar que el body
    // hiciera scroll. Los hijos directos no se encogen.
    dashboardPanel: {
      slots: {
        body: '*:shrink-0'
      }
    }
  }
})
