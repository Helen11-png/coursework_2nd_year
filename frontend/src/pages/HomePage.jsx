import { Link } from "react-router";

import "../styles/home.css";

function HomePage() {
  return (
    <main className="home-dashboard">
      <section className="home-hero">
        <div className="home-hero-content">
          <span className="home-hero-label">MAILFORGE / EMAIL STUDIO</span>

          <h1>
            Письма, которые
            <span> хочется открывать.</span>
          </h1>

          <p>
            Создавайте красивые HTML-письма, управляйте клиентами и готовьте
            рассылки в одном пространстве.
          </p>

          <Link to="/templates" className="home-hero-button">
            Перейти к шаблонам
            <span aria-hidden="true">↗</span>
          </Link>
        </div>

        <div className="home-preview-card">
          <div className="home-letter-caption">
            <span>ПРИМЕР ПИСЬМА</span>
            <span>01 / 03</span>
          </div>

          <div className="home-letter">
            <div className="home-letter-header">
              <div className="home-letter-logo">
                MAILFORGE
                <span aria-hidden="true">✦</span>
              </div>

              <div className="home-letter-title">
                <h2>
                  Добро
                  <br />
                  пожаловать<span>!</span>
                </h2>
              </div>
            </div>

            <div className="home-letter-body">
              <span className="home-letter-category">
                ПРИВЕТСТВЕННОЕ ПИСЬМО
              </span>

              <h3>Рады знакомству!</h3>

              <p>
                Спасибо, что присоединились к нам! Впереди — новые идеи,
                интересные возможности и много вдохновения.
              </p>

              <div className="home-letter-note">
                <span aria-hidden="true">✳</span>
                <span>Рады видеть вас с нами!</span>
              </div>

              <div className="home-letter-footer">
                <strong>MAILFORGE</strong>
                <span>Создано с заботой о каждом письме</span>
              </div>
            </div>
          </div>
        </div>
      </section>
    </main>
  );
}

export default HomePage;
