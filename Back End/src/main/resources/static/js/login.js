/**
 * HRG Construmet — Autenticación Real de Usuarios
 * Conecta con POST /api/auth/login.
 * No persiste contraseñas. Almacena únicamente datos mínimos de sesión en sessionStorage.
 */

document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("loginForm");
  const errorBox = document.getElementById("loginError");
  const submitBtn = document.getElementById("loginSubmit");
  const submitText = document.getElementById("loginBtnText") || submitBtn;
  const userInput = document.getElementById("username");
  const passInput = document.getElementById("password");

  if (!form) return;

  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    const nombreUsuario = userInput.value.trim();
    const password = passInput.value;

    if (!nombreUsuario || !password) {
      showError("Por favor ingresa tanto el nombre de usuario como la contraseña.");
      return;
    }

    clearError();
    setLoading(true);

    try {
      // Descarta tokens de una sesión anterior antes de pedir una sesión nueva.
      sessionStorage.removeItem('hrg_csrf');
      sessionStorage.removeItem('hrg_session');
      const respuesta = await HRG_API.auth.login({ nombreUsuario, password });
      // Compatibilidad con servidores anteriores que devolvían directamente el DTO de usuario.
      const sesion = respuesta?.usuario ?? respuesta;
      if (!sesion || typeof sesion !== 'object' || !sesion.nombreUsuario) {
        throw new Error('El servidor respondió con un formato de sesión no reconocido. Reinicia/actualiza el backend e intenta otra vez.');
      }
      if (respuesta?.csrfToken) sessionStorage.setItem('hrg_csrf', respuesta.csrfToken);

      // Guardar únicamente datos mínimos de usuario y rol en sessionStorage (nunca contraseñas)
      if (sesion && typeof sesion === 'object') {
        sessionStorage.setItem('hrg_session', JSON.stringify({
          idUsuario: sesion.idUsuario,
          nombreUsuario: sesion.nombreUsuario,
          rol: sesion.rol,
          idTrabajador: sesion.idTrabajador,
          trabajador: sesion.trabajador,
          debeCambiarPassword: sesion.debeCambiarPassword
        }));
      }

      window.location.href = "dashboard.html";
    } catch (err) {
      setLoading(false);
      passInput.value = "";
      passInput.focus();

      let msg = "No se pudo iniciar sesión.";
      if (err.status === 401) {
        msg = "Usuario o contraseña incorrectos. Verifica tus credenciales.";
      } else if (err.status === 423) {
        msg = err.message || "La cuenta está bloqueada temporalmente. Espera 15 minutos o solicita ayuda al administrador.";
      } else if (err.status === 403) {
        msg = "Tu cuenta se encuentra inactiva o bloqueada. Contacta al administrador.";
      } else if (err.isNetworkError || err.status === 0) {
        msg = "No se pudo conectar con el servidor (puerto 8080). Comprueba que el backend esté iniciado.";
      } else if (err.message) {
        msg = err.message;
      }
      showError(msg);
    }
  });

  function showError(msg) {
    if (!errorBox) return;
    errorBox.textContent = msg;
    errorBox.classList.add("show");
  }

  function clearError() {
    if (!errorBox) return;
    errorBox.textContent = "";
    errorBox.classList.remove("show");
  }

  function setLoading(loading) {
    if (!submitBtn) return;
    submitBtn.disabled = loading;
    submitText.textContent = loading ? "Autenticando..." : "Ingresar al sistema";
  }
});
