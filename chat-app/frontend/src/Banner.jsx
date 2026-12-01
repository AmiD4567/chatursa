export default function Banner({ prefix, icon, children, actions }) {
  return (
    <div className={prefix}>
      <div className={`${prefix}-content`}>
        <span className={`${prefix}-icon`}>{icon}</span>
        <div className={`${prefix}-text`}>{children}</div>
      </div>
      <div className={`${prefix}-actions`}>{actions}</div>
    </div>
  );
}
