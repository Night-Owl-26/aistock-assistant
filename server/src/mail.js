// Sends the few emails the server needs (password reset codes) through the owner's own SMTP account,
// for example Gmail with an app password. Without SMTP settings nothing is sent and the administrator reads codes instead.
import nodemailer from 'nodemailer'

export function mailer(cfg, transport = null, log = null) {
  const configured = () => !!(cfg.smtpHost && cfg.smtpUser && cfg.smtpPass)
  let t = transport
  const get = () => t ?? (t = nodemailer.createTransport({
    host: cfg.smtpHost, port: cfg.smtpPort, secure: cfg.smtpPort === 465,
    // Gmail app passwords are often pasted with spaces ("abcd efgh ijkl mnop"); Gmail wants them without.
    auth: { user: cfg.smtpUser, pass: String(cfg.smtpPass).replace(/\s+/g, '') },
    // Fail in seconds, not minutes, so the phone gets an answer while the person is still waiting.
    connectionTimeout: 10_000, greetingTimeout: 10_000, socketTimeout: 20_000,
  }))
  /** Last time sending worked / failed, shown on /healthz so a broken SMTP setup is visible. */
  const state = { ok: null, error: null, at: null }
  return {
    configured: () => transport != null || configured(),
    state: () => ({ configured: transport != null || configured(), ...state }),
    async send(to, subject, text) {
      try {
        await get().sendMail({ from: cfg.smtpFrom || cfg.smtpUser, to, subject, text })
        Object.assign(state, { ok: true, error: null, at: new Date().toISOString() })
      } catch (err) {
        Object.assign(state, { ok: false, error: String(err?.code ?? err?.message ?? err).slice(0, 120), at: new Date().toISOString() })
        throw err
      }
    },
    /** Checks the SMTP login once at start-up and logs the result. */
    async verify() {
      if (!configured() || transport) return
      try { await get().verify(); log?.info?.('SMTP ready: password reset emails can be sent') }
      catch (err) {
        Object.assign(state, { ok: false, error: String(err?.code ?? err?.message ?? err).slice(0, 120), at: new Date().toISOString() })
        log?.error?.({ err: String(err) }, 'SMTP login failed: password reset emails will NOT be sent. Check SMTP_* in .env')
      }
    },
  }
}
