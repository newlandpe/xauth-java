// End-to-end tests for the Paper/Spigot plugin. Starts xauthd and a Spigot or Paper server with the XAuth JAR,
// joins with mineflayer bots, and runs the scenarios in scenarios.js.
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
const { waitFor } = require('./harness')
const scenarios = require('./scenarios')

const XAUTHD_PORT = 50052
const WORK = path.join(__dirname, 'work')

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

// Starts a process in dir, keeps its output in `output`, and copies it to dir/<name>.log.
function start(name, command, args, dir, env = process.env) {
  const child = spawn(command, args, { cwd: dir, env, stdio: ['pipe', 'pipe', 'pipe'] })
  // Appends, so a restarted process keeps the earlier log.
  const log = fs.createWriteStream(path.join(dir, `${name}.log`), { flags: 'a' })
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
  const timeout = setTimeout(() => child.kill('SIGKILL'), 30000)
  try {
    await exited
  } finally {
    clearTimeout(timeout)
  }
}

async function main() {
  const xauthdBin = requireEnv('XAUTHD_BIN')
  const xauthdTemplates = requireEnv('XAUTHD_TEMPLATES')
  const serverJar = requireEnv('SERVER_JAR')
  const plugin = pluginJar()

  fs.rmSync(WORK, { recursive: true, force: true })
  const xauthdDir = path.join(WORK, 'xauthd')
  const xauthdConfigDir = path.join(xauthdDir, 'xauthd')
  const serverDir = path.join(WORK, 'server')
  fs.mkdirSync(xauthdConfigDir, { recursive: true })
  fs.mkdirSync(path.join(serverDir, 'plugins'), { recursive: true })
  fs.copyFileSync(path.join(__dirname, 'xauthd.toml'), path.join(xauthdConfigDir, 'xauthd.toml'))
  fs.cpSync(xauthdTemplates, path.join(xauthdConfigDir, 'templates'), { recursive: true })
  fs.copyFileSync(path.join(__dirname, 'server.properties'), path.join(serverDir, 'server.properties'))
  fs.copyFileSync(plugin, path.join(serverDir, 'plugins', path.basename(plugin)))
  fs.writeFileSync(path.join(serverDir, 'eula.txt'), 'eula=true\n')

  let xauthd
  const waitForStream = () => waitFor(
    () => xauthd.assertRunning() || xauthd.output.includes('Registered NDJSON-RPC streaming channel for server: java-1'),
    30000, 'the plugin to register its command stream with xauthd',
  )
  const startXauthd = async () => {
    xauthd = start('xauthd', xauthdBin, ['start'], xauthdDir, {
      ...process.env,
      XDG_CONFIG_HOME: xauthdDir,
      RUST_LOG: 'warn,xauth_core::transport::rpc=info',
    })
    await waitFor(() => xauthd.assertRunning() || portOpen(XAUTHD_PORT), 120000, 'xauthd to listen')
  }
  const stopXauthd = () => stop(xauthd, () => xauthd.kill('SIGTERM'))
  let server
  const failures = []
  try {
    console.log(`Starting xauthd and ${path.basename(serverJar)} with ${path.basename(plugin)}`)
    await startXauthd()
    server = start('server', 'java', ['-Xmx2G', '-jar', serverJar, '--nogui'], serverDir)
    await waitFor(() => server.assertRunning() || /\]: Done \(/.test(server.output), 300000, 'the server to start')
    if (!/\[XAuth\] Enabling XAuth/.test(server.output)) throw new Error('The server started without enabling XAuth')

    await waitForStream()

    // Runs a console command and waits for a console line that contains expected.
    const runCommand = async (command, expected) => {
      const from = server.output.length
      server.stdin.write(`${command}\n`)
      const printed = () => server.output.slice(from).replace(/\x1b\[[0-9;]*m|§./g, '')
      await waitFor(() => printed().includes(expected), 10000, `"${expected}" after the console command ${command}`)
    }

    for (const [name, scenario] of Object.entries(scenarios)) {
      try {
        await scenario({ runCommand, startXauthd, stopXauthd, waitForStream, pluginConfig: path.join(serverDir, 'plugins', 'XAuth', 'config.yml') })
        console.log(`ok   ${name}`)
      } catch (error) {
        failures.push(name)
        console.log(`FAIL ${name}\n     ${error.message}`)
      }
    }
  } finally {
    if (server) await stop(server, () => server.stdin.write('stop\n'))
    if (xauthd) await stopXauthd()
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
