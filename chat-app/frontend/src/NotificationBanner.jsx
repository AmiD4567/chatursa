import Banner from './Banner';

export default function NotificationBanner({
  show,
  onEnable,
  onDismiss
}) {
  if (!show) return null;
  return (
    <Banner
      prefix="notification-banner"
      icon="🔔"
      actions={
        <>
          <button className="notification-banner-btn" onClick={onEnable}>
            Включить
          </button>
          <button className="notification-banner-dismiss" aria-label="Закрыть" onClick={onDismiss}>
            ✕
          </button>
        </>
      }
    >
      <strong>Включите уведомления браузера</strong>
      <p>Чтобы получать уведомления о новых сообщениях, включите их в настройках браузера</p>
    </Banner>
  );
}
