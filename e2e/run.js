// End-to-end tests for the Paper/Spigot plugin. Starts xauthd and a Spigot or Paper server with the XAuth JAR,
// joins with mineflayer bots, and checks registration, login, auto-login, and the login timeout.
//
// Environment:
//   XAUTHD_BIN        the xauthd binary (xauth-core)
//   XAUTHD_TEMPLATES  the templates directory from the xauthd repository
//   SERVER_JAR        a Spigot or Paper server JAR
//   MINECRAFT_VERSION optional; the server's Minecraft version, 1.20.4 by default
//   PLUGIN_JAR        optional; defaults to the JAR from `./gradlew :paper:build`
const { spawn } = require('child_process')
const fs = require('fs')
const net = require('net')
const path = require('path')
const mineflayer = require('mineflayer')

const MINECRAFT_VERSION = process.env.MINECRAFT_VERSION || '1.20.4'
const XAUTHD_PORT = 50051
const SERVER_PORT = 25565
const WORK = path.join(__dirname, 'work')

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

function requireEnv(name) {
  if (!process.env[name]) throw new Error(`Set ${name}; see the comment at the top of e2e/run.js`)
  return path.resolve(process.env[name])
}

function pluginJar() {
  if (process.env.PLUGIN_JAR) return path.resolve(process.env.PLUGIN_JAR)
  const dir = path.join(__dirname, '..', 'paper', 'build', 'libs')
  const jar = fs.existsSync(dir) && fs.readdirSync(dir).find((name) => /^XAuth-Paper-.*\.jar$/.test(name))
  if (!jar) throw new Error(`No XAuth-Paper JAR in ${dir}; run ./gradlew :paper:build first`)
  return path.join(dir, jar)
}

// Polls check() until it returns true. check() may throw to fail early.
async function waitFor(check, timeoutMs, description) {
  const deadline = Date.now() + timeoutMs
  while (!(await check())) {
    if (Date.now() > deadline) throw new Error(`Timed out after ${timeoutMs / 1000}s waiting for ${description}`)
    await sleep(200)
  }
}

// Starts a process in dir, keeps its output in `output`, and copies it to dir/<name>.log.
function start(name, command, args, dir) {
  const child = spawn(command, args, { cwd: dir, stdio: ['pipe', 'pipe', 'pipe'] })
  const log = fs.createWriteStream(path.join(dir, `${name}.log`))
  child.output = ''
  for (const stream of [child.stdout, child.stderr]) {
    stream.on('data', (chunk) => {
      child.output += chunk
      log.write(chunk)
    })
  }
  child.assertRunning = () => {
    if (child.exitCode !== null) throw new Error(`${name} exited with code ${child.exitCode}; see ${dir}/${name}.log`)
  }
  return child
}

function portOpen(port) {
  return new Promise((resolve) => {
    const socket = net.connect(port, '127.0.0.1')
    socket.once('connect', () => {
      socket.end()
      resolve(true)
    })
    socket.once('error', () => resolve(false))
  })
}

async function stop(child, gracefully) {
  if (child.exitCode !== null) return
  const exited = new Promise((resolve) => child.once('exit', resolve))
  gracefully()
  if (await Promise.race([exited.then(() => true), sleep(30000)])) return
  child.kill('SIGKILL')
  await exited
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

const scenarios = {
  'a new player is restricted until they register': async () => {
    const player = await Player.join('Alice')
    try {
      await player.expect('Please register with /register')
      player.send('hello before auth')
      await player.expect('You must log in to chat.')
      player.send('/help')
      await player.expect('You must log in to use this command.')
      player.send('/register Secret123 Wrong123')
      await player.expect('Passwords do not match.')
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
      player.send('hello after auth')
      await player.expect('<Alice> hello after auth')
    } finally {
      await player.quit()
    }
  },

  'a returning player logs in automatically, logs out, and logs in with a password': async () => {
    const player = await Player.join('Alice')
    try {
      await player.expect('You have been automatically logged in.')
      player.send('/logout')
      await player.expect('You have been logged out.')
      player.send('hello after logout')
      await player.expect('You must log in to chat.')
      player.send('/login Nope999')
      await player.expect('Incorrect password.')
      player.send('/login Secret123')
      await player.expect('You have successfully logged in!')
    } finally {
      await player.quit()
    }
  },

  'a player who does not log in is kicked after the timeout': async () => {
    const player = await Player.join('Idle')
    try {
      await player.expect('Please register with /register')
      await player.expectKick('You took too long to log in.', 45000)
    } finally {
      await player.quit()
    }
  },
}

async function main() {
  const xauthdBin = requireEnv('XAUTHD_BIN')
  const xauthdTemplates = requireEnv('XAUTHD_TEMPLATES')
  const serverJar = requireEnv('SERVER_JAR')
  const plugin = pluginJar()

  fs.rmSync(WORK, { recursive: true, force: true })
  const xauthdDir = path.join(WORK, 'xauthd')
  const serverDir = path.join(WORK, 'server')
  fs.mkdirSync(xauthdDir, { recursive: true })
  fs.mkdirSync(path.join(serverDir, 'plugins'), { recursive: true })
  fs.copyFileSync(path.join(__dirname, 'xauthd.toml'), path.join(xauthdDir, 'xauthd.toml'))
  fs.cpSync(xauthdTemplates, path.join(xauthdDir, 'templates'), { recursive: true })
  fs.copyFileSync(path.join(__dirname, 'server.properties'), path.join(serverDir, 'server.properties'))
  fs.copyFileSync(plugin, path.join(serverDir, 'plugins', path.basename(plugin)))
  fs.writeFileSync(path.join(serverDir, 'eula.txt'), 'eula=true\n')

  let xauthd
  let server
  const failures = []
  try {
    console.log(`Starting xauthd and ${path.basename(serverJar)} with ${path.basename(plugin)}`)
    xauthd = start('xauthd', xauthdBin, ['start'], xauthdDir)
    await waitFor(() => xauthd.assertRunning() || portOpen(XAUTHD_PORT), 120000, 'xauthd to listen')
    server = start('server', 'java', ['-Xmx2G', '-jar', serverJar, '--nogui'], serverDir)
    await waitFor(() => server.assertRunning() || /\]: Done \(/.test(server.output), 300000, 'the server to start')
    if (!/\[XAuth\] Enabling XAuth/.test(server.output)) throw new Error('The server started without enabling XAuth')

    for (const [name, scenario] of Object.entries(scenarios)) {
      try {
        await scenario()
        console.log(`ok   ${name}`)
      } catch (error) {
        failures.push(name)
        console.log(`FAIL ${name}\n     ${error.message}`)
      }
    }
  } finally {
    if (server) await stop(server, () => server.stdin.write('stop\n'))
    if (xauthd) await stop(xauthd, () => xauthd.kill('SIGTERM'))
  }

  // Stack traces from the plugin mean it threw, even when every scenario passed.
  const errors = server.output.split('\n').filter((line) => /com\.chernegasergiy|\[XAuth\].*(ERROR|SEVERE)|Could not pass event/.test(line))
  if (errors.length) {
    failures.push('server log')
    console.log(`FAIL the server log has XAuth errors:\n${errors.slice(0, 20).join('\n')}`)
  }

  console.log(failures.length ? `${failures.length} failed; logs are in ${WORK}` : 'All end-to-end tests passed')
  process.exitCode = failures.length ? 1 : 0
}

main().catch((error) => {
  console.error(error.message)
  process.exitCode = 1
})
