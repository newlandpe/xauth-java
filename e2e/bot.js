// Usage: node bot.js <username> [command ...]
// Joins the local Spigot server, sends each command 1.5 s apart ("waitN" pauses N seconds),
// and prints every message, title, and the kick reason.
const mineflayer = require('mineflayer')

const [username, ...commands] = process.argv.slice(2)

const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username, version: '1.20.4', auth: 'offline' })
const started = Date.now()
const log = (text) => console.log(`[${((Date.now() - started) / 1000).toFixed(1)}s] ${text}`)

bot.on('messagestr', (message) => log(`chat: ${message}`))
bot.on('title', (title, type) => log(`${type}: ${title}`))
bot.on('kicked', (reason) => log(`KICKED: ${typeof reason === 'string' ? reason : JSON.stringify(reason)}`))
bot.on('error', (error) => log(`error: ${error.message}`))
bot.on('end', (reason) => { log(`end: ${reason}`); process.exit(0) })
bot.once('spawn', async () => {
  log(`spawned at ${bot.entity.position} gamemode=${bot.game.gameMode}`)
  for (const command of commands) {
    await new Promise((resolve) => setTimeout(resolve, 1500))
    if (command.startsWith('wait')) {
      await new Promise((resolve) => setTimeout(resolve, Number(command.slice(4)) * 1000))
      continue
    }
    log(`> ${command}`)
    bot.chat(command)
  }
  await new Promise((resolve) => setTimeout(resolve, 2500))
  log(`final position ${bot.entity.position}`)
  bot.quit()
})
setTimeout(() => { log('timeout'); process.exit(1) }, 60000)
