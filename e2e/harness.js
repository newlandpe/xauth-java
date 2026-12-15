// Shared helpers for the end-to-end scenarios: polling and a Minecraft bot that records what it sees.
const mineflayer = require('mineflayer')

const MINECRAFT_VERSION = process.env.MINECRAFT_VERSION || '1.20.4'
const SERVER_PORT = 25565

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

// Polls check() until it returns true. check() may throw to fail early. description may be a function,
// so it describes the state at the timeout.
async function waitFor(check, timeoutMs, description) {
  const deadline = Date.now() + timeoutMs
  while (!(await check())) {
    if (Date.now() > deadline) throw new Error(`Timed out after ${timeoutMs / 1000}s waiting for ${typeof description === 'function' ? description() : description}`)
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
      bot.once('end', (reason) => reject(new Error(`${username} could not join: ${player.kickReason ?? reason}`)))
    })
    return player
  }

  // Joins and expects the server to refuse or kick the player with a message that contains text.
  static async expectRefused(username, text, timeoutMs = 10000) {
    let player
    try {
      player = await Player.join(username)
    } catch (error) {
      if (error.message.includes(text)) return
      throw error
    }
    try {
      await player.expectKick(text, timeoutMs)
    } finally {
      await player.quit()
    }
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
    // Without a listener, an 'error' event would crash the run; 'end' reports every disconnect.
    bot.on('error', () => {})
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
      () => `${this.username} to see "${text}"; received: ${JSON.stringify(this.messages.slice(this.seen))}`,
    )
  }

  async expectKick(text, timeoutMs) {
    await waitFor(() => !this.connected, timeoutMs, `${this.username} to be kicked`)
    if (!this.kickReason?.includes(text)) throw new Error(`${this.username} was disconnected with ${this.kickReason}, expected "${text}"`)
  }

  // Whether the other player is in this bot's player list. Hidden players are removed from it.
  sees(username) {
    return username in this.bot.players
  }

  // Waits for the bot's x and z to reach the given point.
  async expectAt(x, z) {
    const at = () => this.bot.entity.position
    await waitFor(
      () => Math.abs(at().x - x) < 0.5 && Math.abs(at().z - z) < 0.5,
      10000,
      () => `${this.username} to reach x=${x} z=${z}; it is at ${at()}`,
    )
  }

  // Waits until the bot stands on a block, for example after the plugin teleports it into the air.
  async land() {
    await waitFor(() => this.bot.entity.onGround, 15000, `${this.username} to land`)
  }

  // Tries to break the block under the bot and returns its position. mineflayer shows the block as broken
  // even when the server cancels the break, so check the result on the server.
  async digBelow() {
    const block = this.bot.blockAt(this.bot.entity.position.offset(0, -1, 0))
    await Promise.race([this.bot.dig(block).catch(() => {}), sleep(5000)])
    this.bot.stopDigging()
    return block.position
  }

  // Tries to open the container at position and reports whether its window opened.
  async canOpen(position) {
    let opened = false
    const onOpen = (window) => {
      opened = true
      this.bot.closeWindow(window)
    }
    this.bot.once('windowOpen', onOpen)
    this.bot.activateBlock(this.bot.blockAt(position)).catch(() => {})
    await sleep(3000)
    this.bot.removeListener('windowOpen', onOpen)
    return opened
  }

  async quit() {
    if (!this.connected) return
    this.bot.quit()
    await waitFor(() => !this.connected, 10000, `${this.username} to disconnect`)
  }
}

module.exports = { sleep, waitFor, Player }
