// Shared helpers for the end-to-end scenarios: polling and a Minecraft bot that records what it sees.
const mineflayer = require('mineflayer')

const MINECRAFT_VERSION = process.env.MINECRAFT_VERSION || '1.20.4'
const SERVER_PORT = 25565

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

// Polls check() until it returns true. check() may throw to fail early.
async function waitFor(check, timeoutMs, description) {
  const deadline = Date.now() + timeoutMs
  while (!(await check())) {
    if (Date.now() > deadline) throw new Error(`Timed out after ${timeoutMs / 1000}s waiting for ${description}`)
    await sleep(200)
  }
}

// A bot connected to the test server that records every chat line it receives.
class Player {
  static async join(username) {
    // logErrors is off because a kick resets the connection; join() and `connected` report disconnects instead.
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: SERVER_PORT, username, version: MINECRAFT_VERSION, auth: 'offline', logErrors: false })
    const player = new Player(username, bot)
    await new Promise((resolve, reject) => {
      bot.once('spawn', resolve)
      bot.once('error', reject)
      bot.once('end', (reason) => reject(new Error(`${username} disconnected before spawning: ${reason}`)))
    })
    return player
  }

  constructor(username, bot) {
    this.username = username
    this.bot = bot
    this.messages = []
    this.seen = 0
    this.kickReason = null
    this.connected = true
    bot.on('messagestr', (message) => this.messages.push(message))
    bot.on('kicked', (reason) => (this.kickReason = typeof reason === 'string' ? reason : JSON.stringify(reason)))
    bot.on('end', () => (this.connected = false))
  }

  send(text) {
    this.bot.chat(text)
  }

  // Waits for a chat line containing text that arrived after the previous expected line.
  async expect(text, timeoutMs = 10000) {
    await waitFor(
      () => {
        const index = this.messages.findIndex((message, i) => i >= this.seen && message.includes(text))
        if (index >= 0) this.seen = index + 1
        return index >= 0
      },
      timeoutMs,
      `${this.username} to see "${text}"; received: ${JSON.stringify(this.messages.slice(this.seen))}`,
    )
  }

  async expectKick(text, timeoutMs) {
    await waitFor(() => !this.connected, timeoutMs, `${this.username} to be kicked`)
    if (!this.kickReason?.includes(text)) throw new Error(`${this.username} was disconnected with ${this.kickReason}, expected "${text}"`)
  }

  async quit() {
    if (!this.connected) return
    this.bot.quit()
    await waitFor(() => !this.connected, 10000, `${this.username} to disconnect`)
  }
}

module.exports = { sleep, waitFor, Player }
