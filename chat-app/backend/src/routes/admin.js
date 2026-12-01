/**
 * Админ-панель. Извлечено из server.js без изменений логики.
 * Регистрация выполняется после initDatabase() — зависимости передаются через deps.
 */
const path = require('path');
const fs = require('fs');
const { DELETED_USER_ID } = require('../utils');

module.exports = function register(app, deps) {
  const { db, io, onlineUsers, UPLOADS_PATH, decryptText, uuidv4, bcrypt, speakeasy, QRCode, admin, checkAdmin, emitToUser, getChatWithDetails } = deps;

app.get('/api/admin/check', (req, res) => {
  const { userId } = req.query;

  if (!userId) {
    return res.status(400).json({ error: 'userId обязателен' });
  }

  const isAdmin = checkAdmin(userId);
  res.json({ isAdmin });
});

// Получение статистики системы
app.get('/api/admin/stats', (req, res) => {
  const { userId } = req.query;

  // Проверяем админа
  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }
  
  const totalUsers = db.prepare("SELECT COUNT(*) as count FROM users WHERE id != 'deleted-user'").get()?.count || 0;
  const totalMessages = db.prepare('SELECT COUNT(*) as count FROM messages').get()?.count || 0;
  const totalFiles = db.prepare('SELECT COUNT(*) as count FROM messages WHERE file_data IS NOT NULL').get()?.count || 0;
  const onlineUsersCount = Array.from(onlineUsers).length;
  
  // Размер папки uploads
  let uploadsSize = 0;
  try {
    if (fs.existsSync(UPLOADS_PATH)) {
      const files = fs.readdirSync(UPLOADS_PATH);
      files.forEach(file => {
        const filePath = path.join(UPLOADS_PATH, file);
        uploadsSize += fs.statSync(filePath).size;
      });
    }
  } catch (e) {}
  
  res.json({
    totalUsers,
    totalMessages,
    totalFiles,
    onlineUsers: onlineUsersCount,
    uploadsSize
  });
});

// График сообщений по дням — для админ-дашборда.
// Метрика отражает только живое общение людей:
//  - исключены личные чаты с ботом-помощником (bot-chat-*) и ИИ-агентом (ai-chat-*);
//  - исключены сообщения бота 'Помощник' в общем/групповых чатах (приветствия новых
//    пользователей, напоминания, «мысли дня» из jobs.js, объявления о днях рождения);
//  - исключены системные сообщения (is_system=1: «X создал группу», «X покинул чат»).
// Так авто-сообщения бота не маскируют падение реальной активности.
app.get('/api/admin/messages-daily', (req, res) => {
  const { userId } = req.query;

  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  const allowed = [7, 14, 30, 90];
  let days = parseInt(req.query.days, 10);
  if (!allowed.includes(days)) days = 14;

  const rows = db.prepare(`
    SELECT DATE(timestamp) as day, COUNT(*) as count
    FROM messages
    WHERE timestamp >= date('now', ?)
      AND chat_id NOT LIKE 'bot-chat-%'
      AND chat_id NOT LIKE 'ai-chat-%'
      AND (sender_id IS NULL OR sender_id != (SELECT id FROM users WHERE username = 'Помощник'))
      AND (is_system = 0 OR is_system IS NULL)
    GROUP BY day
    ORDER BY day
  `).all(`-${days} days`);

  // Заполняем нулевые дни, чтобы график был непрерывным (days+1 точек вкл. сегодня).
  // ВАЖНО: ключи дня берём в UTC, чтобы совпадало с DATE(timestamp) в SQL
  // (SQLite date() парсит ISO-Z как UTC). Иначе для не-UTC таймзон сегодняшний
  // бар всегда показывал 0 — сообщения «уезжали» на вчерашний ключ.
  const counts = new Map(rows.map(r => [r.day, r.count]));
  const now = new Date();
  const todayUtcMs = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const points = [];
  let total = 0;
  for (let i = days; i >= 0; i--) {
    const day = new Date(todayUtcMs - i * 86400000).toISOString().slice(0, 10);
    const count = counts.get(day) || 0;
    points.push({ day, count });
    total += count;
  }

  res.json({ points, days, total });
});

// Получение списка всех пользователей
app.get('/api/admin/users', (req, res) => {
  const { userId } = req.query;

  // Проверяем админа
  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  const userList = db.prepare("SELECT id, username, email, full_name, status, is_admin, created_at, last_seen, host, ip_address, can_book_meeting_room, can_edit_wiki, app_version FROM users WHERE id != 'deleted-user' ORDER BY username").all().map(row => ({
    id: row.id,
    username: row.username,
    email: row.email,
    full_name: row.full_name,
    status: row.status,
    is_admin: row.is_admin,
    created_at: row.created_at,
    last_seen: row.last_seen,
    host: row.host || 'unknown',
    ip_address: row.ip_address || 'unknown',
    can_book_meeting_room: row.can_book_meeting_room || 0,
    can_edit_wiki: row.can_edit_wiki || 0,
    app_version: row.app_version || null
  }));

  // Версия сервера для бейджей «актуальная/устарела» — читаем безопасно
  let serverVersion = '1.0.0';
  try {
    const pkg = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'package.json'), 'utf8'));
    serverVersion = pkg.version || '1.0.0';
  } catch (e) { /* package.json недоступен — используем дефолт */ }

  res.json({ users: userList, serverVersion });
});

// Блокировка/разблокировка пользователя
app.put('/api/admin/users/:userId/status', (req, res) => {
  const { userId } = req.params;
  const { status } = req.body;
  const { adminId } = req.query;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }
  
  db.run('UPDATE users SET status = ? WHERE id = ?', [status, userId]);

  
  res.json({ success: true });
});

// Удаление пользователя
app.delete('/api/admin/users/:userId', (req, res) => {
  const { userId } = req.params;
  const { adminId } = req.query;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  if (!userId) {
    return res.status(400).json({ error: 'userId обязателен' });
  }

  if (userId === adminId) {
    return res.status(400).json({ error: 'Нельзя удалить собственный аккаунт' });
  }

  if (userId === DELETED_USER_ID || userId === 'ai-agent') {
    return res.status(400).json({ error: 'Служебный аккаунт удалить нельзя' });
  }

  const target = db.prepare('SELECT id, username FROM users WHERE id = ?').get(userId);
  if (!target) {
    return res.status(404).json({ error: 'Пользователь не найден' });
  }

  if (target.username === 'Root') {
    return res.status(400).json({ error: 'Нельзя удалить аккаунт Root' });
  }

  // Всё удаление — одной транзакцией: при любой ошибке изменения откатываются.
  // Иначе промежуточные DELETE фиксировались бы и данные терялись частично.
  const removeUser = db.transaction(() => {
    // 1. Группы, где пользователь был владельцем: передаём владение
    const ownedGroups = db.prepare(`
      SELECT cp.chat_id AS chatId
      FROM chat_participants cp
      JOIN chats c ON c.id = cp.chat_id
      WHERE cp.user_id = ? AND cp.role = 'creator' AND c.type = 'group'
    `).all(userId);

    for (const { chatId } of ownedGroups) {
      const successor = db.prepare(`
        SELECT user_id AS userId
        FROM chat_participants
        WHERE chat_id = ? AND user_id != ?
        ORDER BY joined_at ASC, rowid ASC
        LIMIT 1
      `).get(chatId, userId);

      if (successor) {
        db.run("UPDATE chat_participants SET role = 'creator' WHERE chat_id = ? AND user_id = ?", [chatId, successor.userId]);
        continue;
      }

      // Участников не осталось — группа больше не нужна
      const msgIds = db.prepare('SELECT id FROM messages WHERE chat_id = ?').all(chatId).map(r => r.id);
      const delReads = db.prepare('DELETE FROM message_reads WHERE message_id = ?');
      const delUnread = db.prepare('DELETE FROM unread_messages WHERE message_id = ?');
      const delHidden = db.prepare('DELETE FROM message_hidden WHERE message_id = ?');
      for (const msgId of msgIds) {
        delReads.run(msgId);
        delUnread.run(msgId);
        delHidden.run(msgId);
      }
      db.run('DELETE FROM messages WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM unread_messages WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM scheduled_messages WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM polls WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM chat_user_settings WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM group_e2ee_keys WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM chat_participants WHERE chat_id = ?', [chatId]);
      db.run('DELETE FROM chats WHERE id = ?', [chatId]);
    }

    // 2. Личные чаты: переписка у собеседника сохраняется, участник подменяется
    // служебным аккаунтом. OR IGNORE — если он уже там (удалён второй собеседник),
    // строку затем уберёт шаг 3.
    db.run(`
      UPDATE OR IGNORE chat_participants
      SET user_id = ?
      WHERE user_id = ? AND chat_id IN (SELECT id FROM chats WHERE type = 'direct')
    `, [DELETED_USER_ID, userId]);

    // 3. Остальные участия в чатах
    db.run('DELETE FROM chat_participants WHERE user_id = ?', [userId]);

    // 4. Авторство сообщений
    db.run('UPDATE messages SET sender_id = ? WHERE sender_id = ?', [DELETED_USER_ID, userId]);
    db.run('UPDATE messages SET pinned_by = NULL WHERE pinned_by = ?', [userId]);
    db.run('UPDATE messages SET deleted_by = NULL WHERE deleted_by = ?', [userId]);

    // 5. Брони переговорной сохраняем, отвязывая организатора
    db.run('UPDATE meeting_room_bookings SET organizer_id = NULL WHERE organizer_id = ?', [userId]);
    db.run('DELETE FROM meeting_room_booking_participants WHERE user_id = ?', [userId]);

    // 6. Пользовательские данные без внешних ключей на users
    db.run('DELETE FROM calendar_tasks WHERE user_id = ?', [userId]);
    db.run('DELETE FROM task_shares WHERE from_user_id = ? OR to_user_id = ?', [userId, userId]);
    db.run('DELETE FROM chat_user_settings WHERE user_id = ?', [userId]);
    db.run('DELETE FROM unread_messages WHERE user_id = ?', [userId]);
    db.run('DELETE FROM message_reads WHERE user_id = ?', [userId]);
    db.run('DELETE FROM message_hidden WHERE user_id = ?', [userId]);
    db.run('DELETE FROM group_e2ee_keys WHERE user_id = ?', [userId]);
    db.run('DELETE FROM poll_votes WHERE user_id = ?', [userId]);
    db.run('DELETE FROM announcement_reads WHERE user_id = ?', [userId]);
    db.run('DELETE FROM wiki_article_allowed_users WHERE user_id = ?', [userId]);
    db.run('DELETE FROM wiki_category_editors WHERE user_id = ?', [userId]);
    db.run('DELETE FROM sent_daily_thoughts WHERE user_id = ?', [userId]);
    db.run('DELETE FROM hr_requests WHERE user_id = ?', [userId]);
    db.run('DELETE FROM hr_approvals WHERE approver_id = ?', [userId]);
    db.run('DELETE FROM calls WHERE initiator_id = ? OR peer_id = ?', [userId, userId]);
    db.run('DELETE FROM admin_user_sessions WHERE user_id = ?', [userId]);
    db.run('DELETE FROM user_sessions WHERE user_id = ?', [userId]);

    // 7. Таблицы с внешним ключом на users (без ON DELETE CASCADE)
    db.run('DELETE FROM user_device_sessions WHERE user_id = ?', [userId]);
    db.run('DELETE FROM fcm_tokens WHERE user_id = ?', [userId]);
    db.run('DELETE FROM push_subscriptions WHERE user_id = ?', [userId]);
    db.run('DELETE FROM support_requests WHERE user_id = ?', [userId]);
    db.run('DELETE FROM scheduled_messages WHERE user_id = ?', [userId]);

    // 8. Авторство в разделах
    db.run('UPDATE chats SET created_by = ? WHERE created_by = ?', [DELETED_USER_ID, userId]);
    db.run('UPDATE announcements SET created_by = ? WHERE created_by = ?', [DELETED_USER_ID, userId]);
    db.run('UPDATE polls SET creator_id = ? WHERE creator_id = ?', [DELETED_USER_ID, userId]);
    db.run('UPDATE wiki_articles SET created_by = NULL WHERE created_by = ?', [userId]);
    db.run('UPDATE wiki_articles SET updated_by = NULL WHERE updated_by = ?', [userId]);

    // 9. Сам пользователь
    db.run('DELETE FROM users WHERE id = ?', [userId]);
  });

  try {
    removeUser();
  } catch (err) {
    console.error('Ошибка удаления пользователя:', err);
    return res.status(500).json({ error: 'Ошибка удаления пользователя' });
  }

  res.json({ success: true });
});

// API для создания пользователя администратором
app.post('/api/admin/users', async (req, res) => {
  const { username, email, password, is_admin, adminId } = req.body;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  if (!username || !email || !password) {
    return res.status(400).json({ error: 'Все поля обязательны' });
  }

  if (password.length < 6) {
    return res.status(400).json({ error: 'Пароль должен быть не менее 6 символов' });
  }

  // Приводим email к нижнему регистру для сравнения
  const emailLower = email.toLowerCase();

  // Проверка существующего пользователя
  const existingUser = db.prepare('SELECT * FROM users WHERE username = ? OR email = ?').get(username, emailLower);
  if (existingUser) {
    return res.status(400).json({ error: 'Пользователь с таким именем или email уже существует' });
  }

  // Хеширование пароля
  const passwordHash = await bcrypt.hash(password, 10);
  const userId = uuidv4();
  const avatar = `https://ui-avatars.com/api/?name=${encodeURIComponent(username)}&background=random`;

  try {
    db.run(`
      INSERT INTO users (id, username, email, password_hash, avatar, status, is_admin)
      VALUES (?, ?, ?, ?, ?, 'offline', ?)
    `, [userId, username, emailLower, passwordHash, avatar, is_admin || 0]);


    res.json({
      success: true,
      user: {
        id: userId,
        username,
        email: emailLower,
        avatar,
        is_admin: is_admin || 0
      }
    });
  } catch (err) {
    console.error('Ошибка создания пользователя:', err);
    res.status(500).json({ error: 'Ошибка при создании пользователя' });
  }
});

// API для изменения прав администратора
app.put('/api/admin/users/:userId/rights', (req, res) => {
  const { userId } = req.params;
  const { is_admin, adminId } = req.body;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    db.run('UPDATE users SET is_admin = ? WHERE id = ?', [is_admin ? 1 : 0, userId]);


    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка изменения прав:', err);
    res.status(500).json({ error: 'Ошибка при изменении прав' });
  }
});

// API для изменения права на бронирование переговорной
app.put('/api/admin/users/:userId/meeting-room-rights', (req, res) => {
  const { userId } = req.params;
  const { can_book_meeting_room, adminId } = req.body;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  // Root всегда имеет право на бронирование
  const userCheck = db.prepare('SELECT username FROM users WHERE id = ?').get(userId);
  if (userCheck && userCheck.username === 'Root') {
    return res.status(400).json({ error: 'Нельзя изменить права Root' });
  }

  try {
    db.run('UPDATE users SET can_book_meeting_room = ? WHERE id = ?', [can_book_meeting_room ? 1 : 0, userId]);


    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка изменения права на бронирование:', err);
    res.status(500).json({ error: 'Ошибка при изменении права' });
  }
});

// API для изменения права на редактирование wiki
app.put('/api/admin/users/:userId/wiki-rights', (req, res) => {
  const { userId } = req.params;
  const { can_edit_wiki, adminId } = req.body;

  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  const userCheck = db.prepare('SELECT username FROM users WHERE id = ?').get(userId);
  if (userCheck && userCheck.username === 'Root') {
    return res.status(400).json({ error: 'Нельзя изменить права Root' });
  }

  try {
    db.run('UPDATE users SET can_edit_wiki = ? WHERE id = ?', [can_edit_wiki ? 1 : 0, userId]);
    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка изменения права на wiki:', err);
    res.status(500).json({ error: 'Ошибка при изменении права' });
  }
});

// API для сброса пароля пользователя
app.put('/api/admin/users/:userId/reset-password', async (req, res) => {
  const { userId } = req.params;
  const { newPassword, adminId } = req.body;

  // Проверяем админа
  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  if (!newPassword || newPassword.length < 6) {
    return res.status(400).json({ error: 'Пароль должен быть не менее 6 символов' });
  }

  try {
    const passwordHash = await bcrypt.hash(newPassword, 10);
    db.run('UPDATE users SET password_hash = ? WHERE id = ?', [passwordHash, userId]);


    // Логируем событие
    const logId = uuidv4();
    const adminUser = db.prepare('SELECT username FROM users WHERE id = ?').get(adminId);
    const adminName = adminUser?.username || 'Admin';
    db.run(`INSERT INTO security_logs (id, event_type, event, user_id, username, status) VALUES (?, ?, ?, ?, ?, ?)`,
      [logId, 'password_reset', `Пароль сброшен администратором ${adminName}`, userId, null, 'success']);


    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка сброса пароля:', err);
    res.status(500).json({ error: 'Ошибка при сбросе пароля' });
  }
});

// ============================================
// 2FA (TOTP) для администраторов
// ============================================

// Генерация TOTP секрета и QR-кода
app.post('/api/admin/2fa/generate', (req, res) => {
  const { userId } = req.body;
  if (!checkAdmin(userId)) return res.status(403).json({ error: 'Доступ запрещён' });

  try {
    const user = db.prepare('SELECT username FROM users WHERE id = ?').get(userId);
    if (!user) return res.status(404).json({ error: 'Пользователь не найден' });

    const secret = speakeasy.generateSecret({ name: `Чат УРСА (${user.username})` });
    // Сохраняем секрет временно (до верификации)
    db.run('UPDATE users SET totp_secret = ? WHERE id = ?', [secret.base32, userId]);

    QRCode.toDataURL(secret.otpauth_url, (err, qrUrl) => {
      if (err) return res.status(500).json({ error: 'Ошибка генерации QR' });
      res.json({ secret: secret.base32, qrCode: qrUrl });
    });
  } catch (err) {
    console.error('Ошибка генерации 2FA:', err);
    res.status(500).json({ error: 'Ошибка генерации 2FA' });
  }
});

// Верификация TOTP и включение 2FA
app.post('/api/admin/2fa/verify', (req, res) => {
  const { userId, token } = req.body;
  if (!checkAdmin(userId)) return res.status(403).json({ error: 'Доступ запрещён' });

  try {
    const user = db.prepare('SELECT totp_secret FROM users WHERE id = ?').get(userId);
    if (!user || !user.totp_secret) return res.status(400).json({ error: 'Секрет не найден. Сгенерируйте ключ сначала.' });

    const verified = speakeasy.totp.verify({ secret: user.totp_secret, encoding: 'base32', token });
    if (!verified) return res.status(400).json({ error: 'Неверный код. Попробуйте снова.' });

    db.run('UPDATE users SET totp_enabled = 1 WHERE id = ?', [userId]);
    res.json({ success: true, message: '2FA включена' });
  } catch (err) {
    console.error('Ошибка верификации 2FA:', err);
    res.status(500).json({ error: 'Ошибка верификации 2FA' });
  }
});

// Отключение 2FA
app.post('/api/admin/2fa/disable', (req, res) => {
  const { userId } = req.body;
  if (!checkAdmin(userId)) return res.status(403).json({ error: 'Доступ запрещён' });

  try {
    db.run('UPDATE users SET totp_secret = NULL, totp_enabled = 0 WHERE id = ?', [userId]);
    res.json({ success: true, message: '2FA отключена' });
  } catch (err) {
    console.error('Ошибка отключения 2FA:', err);
    res.status(500).json({ error: 'Ошибка отключения 2FA' });
  }
});

// API для получения активных сессий
app.get('/api/admin/sessions', (req, res) => {
  const { userId } = req.query;

  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    const sessionsList = db.prepare(`
      SELECT s.id, s.user_id, s.ip_address, s.browser, s.login_time, s.last_activity,
             u.username, u.avatar
      FROM admin_user_sessions s
      LEFT JOIN users u ON s.user_id = u.id
      ORDER BY s.last_activity DESC
    `).all().map(row => ({
      id: row.id,
      user_id: row.user_id,
      ip: row.ip_address,
      browser: row.browser,
      loginTime: row.login_time,
      lastActivity: row.last_activity,
      username: row.username,
      avatar: row.avatar
    }));

    res.json({ sessions: sessionsList });
  } catch (err) {
    console.error('Ошибка получения сессий:', err);
    res.status(500).json({ error: 'Ошибка при получении сессий' });
  }
});

// API для завершения сессии
app.delete('/api/admin/sessions/:sessionId', (req, res) => {
  const { sessionId } = req.params;
  const { adminId } = req.body;

  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    db.run('DELETE FROM admin_user_sessions WHERE id = ?', [sessionId]);


    // Логируем событие
    const logId = uuidv4();
    db.run(`INSERT INTO security_logs (id, event_type, event, status) VALUES (?, ?, ?, ?)`,
      [logId, 'session_terminated', 'Сессия завершена администратором', 'success']);


    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка завершения сессии:', err);
    res.status(500).json({ error: 'Ошибка при завершении сессии' });
  }
});

// API для получения списка файлов
app.get('/api/admin/files', (req, res) => {
  const { userId } = req.query;

  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    const filesList = db.prepare(`
      SELECT id, file_data, timestamp
      FROM messages
      WHERE file_data IS NOT NULL
      ORDER BY timestamp DESC
    `).all().map(row => {
      let fileData;
      try {
        fileData = JSON.parse(row.file_data);
      } catch {
        return null;
      }
      return {
        id: row.id,
        name: fileData.name || 'Без имени',
        url: fileData.url || '',
        size: fileData.size || 0,
        mime_type: fileData.mimetype || '',
        created_at: row.timestamp
      };
    }).filter(Boolean);

    res.json({ files: filesList });
  } catch (err) {
    console.error('Ошибка получения файлов:', err);
    res.status(500).json({ error: 'Ошибка при получении файлов' });
  }
});

// API для удаления файла
app.delete('/api/admin/files/:fileId', (req, res) => {
  const { fileId } = req.params;
  const { adminId } = req.body;

  if (!checkAdmin(adminId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    // Получаем информацию о файле перед удалением
    const fileData = db.prepare('SELECT file_data FROM messages WHERE id = ?').get(fileId);
    const fileUrl = fileData?.file_data;
    
    if (fileUrl) {
      const parsedFileData = JSON.parse(fileUrl);
      const fileName = parsedFileData.url?.split('/').pop();
      if (fileName) {
        const filePath = path.join(UPLOADS_PATH, fileName);
        if (fs.existsSync(filePath)) {
          fs.unlinkSync(filePath);
        }
      }
    }

    // Удаляем запись из БД
    db.run('UPDATE messages SET file_data = NULL WHERE id = ?', [fileId]);


    res.json({ success: true });
  } catch (err) {
    console.error('Ошибка удаления файла:', err);
    res.status(500).json({ error: 'Ошибка при удалении файла' });
  }
});

// API для получения логов безопасности
app.get('/api/admin/security-logs', (req, res) => {
  const { userId } = req.query;

  if (!checkAdmin(userId)) {
    return res.status(403).json({ error: 'Доступ запрещён' });
  }

  try {
    const logsList = db.prepare(`
      SELECT id, event_type, event, user_id, username, ip_address, status, timestamp
      FROM security_logs
      ORDER BY timestamp DESC
      LIMIT 100
    `).all().map(row => ({
      id: row.id,
      event_type: row.event_type,
      event: row.event,
      user_id: row.user_id,
      username: row.username,
      ip_address: row.ip_address,
      status: row.status,
      timestamp: row.timestamp
    }));

    res.json({ logs: logsList });
  } catch (err) {
    console.error('Ошибка получения логов:', err);
    res.status(500).json({ error: 'Ошибка при получении логов' });
  }
});

// ============================================
// API для удаления сообщений
// mode=me       — скрыть только у себя (сообщение остаётся у остальных)
// mode=everyone — удалить у всех: строка сохраняется, рисуется заглушка
// ============================================

// Сколько часов автор может удалять своё сообщение у всех
const DELETE_FOR_EVERYONE_HOURS = 2;

app.delete('/api/admin/messages/:messageId', (req, res) => {
  const { messageId } = req.params;
  const { adminId, userId, mode } = req.query;
  const deleteMode = mode === 'me' ? 'me' : 'everyone';

  // Если передан userId вместо adminId, проверяем существование пользователя
  const userIdToCheck = userId || adminId;
  if (!userIdToCheck) {
    return res.status(400).json({ error: 'userId или adminId обязателен' });
  }

  // Проверяем что userId не является строкой "undefined" (результат интерполяции undefined в URL)
  if (userIdToCheck === 'undefined' || userIdToCheck === 'null') {
    return res.status(400).json({ error: 'Некорректный userId' });
  }

  // Проверяем существование пользователя
  const userData = db.prepare('SELECT id, username, is_admin FROM users WHERE id = ?').get(userIdToCheck);

  if (!userData) {
    return res.status(403).json({ error: 'Пользователь не найден' });
  }

  if (!messageId || messageId === 'undefined' || messageId === 'null') {
    return res.status(400).json({ error: 'messageId обязателен и должен быть валидным' });
  }

  try {
    // Получаем информацию о сообщении для проверки
    const messageData = db.prepare(`
      SELECT m.id, m.chat_id, m.sender_id, m.text as text, m.file_data, m.timestamp,
             m.deleted_at,
             u.username as sender_username
      FROM messages m
      JOIN users u ON m.sender_id = u.id
      WHERE m.id = ?
    `).get(messageId);

    if (!messageData) {
      return res.status(404).json({ error: 'Сообщение не найдено' });
    }
    if (messageData.deleted_at) {
      return res.status(400).json({ error: 'Сообщение уже удалено у всех' });
    }

    const chatId = messageData.chat_id;
    const senderId = messageData.sender_id;
    const text = decryptText(messageData.text || '') || '';
    const fileData = messageData.file_data;
    const senderUsername = messageData.sender_username;

    // Проверяем права на удаление
    // В общем чате (chatId = 'general') могут удалять только администраторы или автор сообщения
    // В других чатах могут удалять все пользователи
    if (chatId === 'general' && userData.is_admin !== 1 && senderId !== userIdToCheck) {
      return res.status(403).json({ error: 'В общем чате сообщения могут удалять только администраторы или автор сообщения' });
    }

    // ─── Режим «только у себя»: скрываем сообщение у этого пользователя ───
    if (deleteMode === 'me') {
      db.run('INSERT OR IGNORE INTO message_hidden (message_id, user_id) VALUES (?, ?)', [messageId, userIdToCheck]);
      db.run('DELETE FROM unread_messages WHERE user_id = ? AND message_id = ?', [userIdToCheck, messageId]);
      db.run('DELETE FROM message_reads WHERE message_id = ? AND user_id = ?', [messageId, userIdToCheck]);

      // Сообщение убираем только у этого пользователя
      emitToUser(userIdToCheck, 'message_hidden', { messageId, chatId });

      return res.json({ success: true, mode: 'me', messageId, chatId });
    }

    // ─── Режим «у обоих»: автор в течение 2 часов либо администратор ───
    const isAdmin = userData.is_admin === 1;
    const isAuthor = senderId === userIdToCheck;
    if (!isAdmin && !isAuthor) {
      return res.status(403).json({ error: 'Удалить у всех можно только своё сообщение' });
    }
    if (!isAdmin) {
      const sentAt = new Date(messageData.timestamp).getTime();
      const deadline = sentAt + DELETE_FOR_EVERYONE_HOURS * 60 * 60 * 1000;
      if (Number.isFinite(sentAt) && Date.now() > deadline) {
        return res.status(403).json({
          error: `Удалить у всех можно только в течение ${DELETE_FOR_EVERYONE_HOURS} часов после отправки`
        });
      }
    }

    const now = new Date().toISOString();

    // Удаляем файл если он есть
    if (fileData) {
      try {
        const parsedFileData = JSON.parse(fileData);
        const fileName = parsedFileData.url?.split('/').pop();
        if (fileName) {
          const filePath = path.join(UPLOADS_PATH, fileName);
          if (fs.existsSync(filePath)) {
            fs.unlinkSync(filePath);
          }
        }
      } catch (e) {
        console.error('Ошибка удаления файла:', e);
      }
    }

    // Мягкое удаление: строка остаётся, чтобы сохранить позицию в ленте,
    // но содержимое затирается — клиент покажет «... удалил сообщение».
    db.run(`
      UPDATE messages
      SET deleted_at = ?, deleted_by = ?, text = NULL, file_data = NULL, poll_id = NULL,
          button_data = NULL, e2ee = 0, e2ee_nonce = NULL, e2ee_ephemeral = NULL
      WHERE id = ?
    `, [now, userIdToCheck, messageId]);

    db.run('DELETE FROM message_reactions WHERE message_id = ?', [messageId]);
    db.run('DELETE FROM message_reads WHERE message_id = ?', [messageId]);
    db.run('DELETE FROM unread_messages WHERE message_id = ?', [messageId]);
    db.run('DELETE FROM message_hidden WHERE message_id = ?', [messageId]);

    // Логируем событие удаления
    const logId = uuidv4();
    db.run(`INSERT INTO security_logs (id, event_type, event, user_id, username, status) VALUES (?, ?, ?, ?, ?, ?)`,
      [logId, 'message_deleted', `Сообщение от ${senderUsername} удалено у всех пользователем ${userData.username}`, senderId, senderUsername, 'warning']);

    // Уведомляем клиентов: строка остаётся, но с признаком удаления
    const deletedMessage = {
      id: messageId,
      chat_id: chatId,
      sender_id: senderId,
      deleted_at: now,
      deleted_by: userIdToCheck,
      deletedByName: userData.username
    };

    io.to(chatId).emit('message_deleted', deletedMessage);

    // Обновляем lastMessage в списках чатов участников: без этого превью
    // удалённого сообщения «зависало» до перезапуска сервера.
    try {
      const participants = db.prepare('SELECT user_id FROM chat_participants WHERE chat_id = ?').all(chatId);
      participants.forEach(p => {
        emitToUser(p.user_id, 'chat_updated', { chatId, chat: getChatWithDetails(chatId, p.user_id) });
      });
    } catch (e) {
      console.error('Ошибка рассылки chat_updated после удаления сообщения:', e.message);
    }

    res.json({
      success: true,
      mode: 'everyone',
      messageId,
      chatId,
      deletedMessage: deletedMessage
    });
  } catch (err) {
    console.error('Ошибка удаления сообщения:', err);
    res.status(500).json({ error: 'Ошибка при удалении сообщения' });
  }
});

// API для регистрации
};
