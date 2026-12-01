import { useState } from "react";
import { useNavigate } from "react-router";
import { login } from "../api/authApi.js";
import "../styles/login.css";

function LoginPage() {
  const navigate = useNavigate();

  // Данные формы
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  // Показывать или скрывать пароль
  const [showPassword, setShowPassword] = useState(false);

  // Ошибка входа и загрузка
  const [loginError, setLoginError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();

    setLoginError("");
    setSubmitting(true);

    try {
      // Проверяем логин и пароль через бэкенд
      await login(email.trim(), password);

      // Переходим на главную после успешного входа
      navigate("/", { replace: true });
    } catch (err) {
      // Показываем ошибку, если вход не удался
      setLoginError(
        err.code === "INVALID_CREDENTIALS"
          ? "Неверный логин или пароль."
          : err.message || "Не удалось войти.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="login-page">
      <form className="login-form" onSubmit={handleSubmit}>
        <h1>Конструктор рассылок</h1>
        <h2>Вход в систему</h2>

        <label htmlFor="login">Логин</label>
        <input
          id="login"
          type="text"
          value={email}
          onChange={(event) => {
            setEmail(event.target.value);
            setLoginError("");
          }}
          className={loginError ? "login-input-error" : ""}
          aria-invalid={Boolean(loginError)}
          autoComplete="username"
          required
        />

        <label htmlFor="password">Пароль</label>

        <div className="password-field">
          <input
            id="password"
            type={showPassword ? "text" : "password"}
            value={password}
            onChange={(event) => {
              setPassword(event.target.value);
              setLoginError("");
            }}
            autoComplete="current-password"
            className={loginError ? "login-input-error" : ""}
            aria-invalid={Boolean(loginError)}
            required
          />

          <button
            type="button"
            className="password-toggle"
            onClick={() => setShowPassword(!showPassword)}
            aria-label={showPassword ? "Скрыть пароль" : "Показать пароль"}
            aria-pressed={showPassword}
          >
            {showPassword ? "Скрыть" : "Показать"}
          </button>
        </div>

        {loginError && (
          <div className="login-error" role="alert">
            {loginError}
          </div>
        )}

        <button type="submit" className="login-submit" disabled={submitting}>
          {submitting ? "Входим..." : "Войти"}
        </button>

        <p className="login-help">
          Нет доступа или забыли пароль?
          <br />
          Обратитесь к администратору.
        </p>
      </form>
    </div>
  );
}

export default LoginPage;
