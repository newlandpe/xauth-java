// The end-to-end scenarios. They run in order against one server and one xauthd database.
const fs = require('fs')
const { Player, sleep, waitFor } = require('./harness')

// Puts a chest next to the player from the console and waits until the player's client has it.
async function placeChest(player, runCommand) {
  const position = player.bot.entity.position.floored().offset(1, 0, 0)
  await runCommand(`setblock ${position.x} ${position.y} ${position.z} minecraft:chest`, 'Changed the block')
  await waitFor(() => player.bot.blockAt(position)?.name === 'chest', 5000, 'the chest to appear')
  return position
}

// Fails unless the server has block at position.
async function expectBlock(runCommand, position, block) {
  const where = `${position.x} ${position.y} ${position.z}`
  await runCommand(`execute if block ${where} ${block} run say ${where} is ${block}`, `${where} is ${block}`)
}

module.exports = {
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
      await player.expect('Please log in with /login')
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

  'an unauthenticated player cannot break blocks or open chests': async ({ runCommand }) => {
    const player = await Player.join('Bob')
    try {
      await player.expect('Please register with /register')
      await player.land()
      const chest = await placeChest(player, runCommand)
      await expectBlock(runCommand, await player.digBelow(), 'minecraft:grass_block')
      if (await player.canOpen(chest)) throw new Error('Bob opened a chest before registering')

      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
      await player.land()
      const chestAfter = await placeChest(player, runCommand)
      if (!(await player.canOpen(chestAfter))) throw new Error('Bob could not open a chest after registering')
      await expectBlock(runCommand, await player.digBelow(), 'minecraft:air')
    } finally {
      await player.quit()
    }
  },

  'unauthenticated players and other players cannot see each other': async () => {
    const alice = await Player.join('Alice')
    const carol = await Player.join('Carol')
    try {
      await alice.expect('You have been automatically logged in.')
      await carol.expect('Please register with /register')
      // Give the server time to send any player list updates.
      await sleep(2000)
      if (alice.sees('Carol')) throw new Error('Alice sees Carol before Carol registers')
      if (carol.sees('Alice')) throw new Error('Carol sees Alice before registering')

      carol.send('/register Secret123 Secret123')
      await carol.expect('You have successfully registered!')
      await waitFor(() => alice.sees('Carol') && carol.sees('Alice'), 5000, 'Alice and Carol to see each other')
    } finally {
      await carol.quit()
      await alice.quit()
    }
  },

  'a player waits for login at the safe spot and returns to where they were': async ({ runCommand }) => {
    const player = await Player.join('Dave')
    try {
      await player.expect('Please register with /register')
      // protection.teleport.coords in the default config.yml.
      await player.expectAt(128.5, 128.5)
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')

      await runCommand('tp Dave 5.5 -62 7.5', 'Teleported Dave')
      await player.expectAt(5.5, 7.5)
      player.send('/logout')
      await player.expect('You have been logged out.')
      await player.expect('Please log in with /login')
      await player.expectAt(128.5, 128.5)
      player.send('/login Secret123')
      await player.expect('You have successfully logged in!')
      await player.expectAt(5.5, 7.5)
    } finally {
      await player.quit()
    }
  },

  'too many wrong passwords lock the account on xauthd': async () => {
    const player = await Player.join('Mallory')
    try {
      await player.expect('Please register with /register')
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
      player.send('/logout')
      await player.expect('You have been logged out.')
      await player.expect('Please log in with /login')
      // security.max_failed_attempts in xauthd.toml.
      for (let attempt = 1; attempt <= 5; attempt++) {
        player.send('/login Wrong123')
        await player.expect('Incorrect password.')
      }
      player.send('/login Secret123')
      await player.expectKick('Too many failed attempts.', 10000)
    } finally {
      await player.quit()
    }

    // The lock lives on xauthd, so it outlasts the connection.
    const again = await Player.join('Mallory')
    try {
      await again.expect('Please log in with /login')
      again.send('/login Secret123')
      await again.expectKick('Too many failed attempts.', 10000)
    } finally {
      await again.quit()
    }
  },

  'commands for another step are refused': async () => {
    const player = await Player.join('Erin')
    try {
      await player.expect('Please register with /register')
      player.send('/login Secret123')
      await player.expect('Login password is not requested at this step.')
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
      player.send('/login Secret123')
      await player.expect('You are already logged in.')
      player.send('/logout')
      await player.expect('You have been logged out.')
      await player.expect('Please log in with /login')
      player.send('/register Secret123 Secret123')
      await player.expect('Registration is not requested at this step.')
    } finally {
      await player.quit()
    }
  },

  'console admin commands look up players and end sessions': async ({ runCommand }) => {
    const alice = await Player.join('Alice')
    try {
      await alice.expect('You have been automatically logged in.')
      await runCommand('xauth status list', '- Alice: Authenticated')
      await runCommand('xauth lookup Mallory', 'Failed Attempts: 5')
      await runCommand('xauth lookup Nobody', 'Player is not registered.')

      await runCommand('xauth status end Alice', 'Session for player Alice has been ended.')
      await alice.expect('Your session has been ended by an administrator.')
      await alice.expect('Please log in with /login')
      await runCommand('xauth status list', '- Alice: Unauthenticated')
      alice.send('/login Secret123')
      await alice.expect('You have successfully logged in!')

      await runCommand('xauth forcepass Erin', 'Player Erin will be forced to change their password on next login.')
    } finally {
      await alice.quit()
    }
  },

  'players are kicked while xauthd is down and can join after it restarts': async ({ startXauthd, stopXauthd }) => {
    await stopXauthd()
    try {
      await Player.expectRefused('Frank', 'Authentication service is temporarily unavailable.', 20000)
    } finally {
      await startXauthd()
    }

    // The plugin's gRPC channel waits a moment before it reconnects, so retry until Frank gets the prompt.
    const joinWithPrompt = async () => {
      const player = await Player.join('Frank').catch(() => null)
      if (!player) return null
      try {
        await player.expect('Please register with /register', 5000)
        return player
      } catch {
        await player.quit()
        return null
      }
    }
    let player = null
    await waitFor(async () => (player = await joinWithPrompt()) !== null, 30000, 'Frank to be asked to register after xauthd restarts')
    try {
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
    } finally {
      await player.quit()
    }
  },

  'a second player from the same IP is refused when max_joins_per_ip is 1': async ({ runCommand, pluginConfig }) => {
    const original = fs.readFileSync(pluginConfig, 'utf8')
    const limited = original.replace('max_joins_per_ip: 0', 'max_joins_per_ip: 1')
    if (limited === original) throw new Error(`max_joins_per_ip: 0 is not in ${pluginConfig}`)
    fs.writeFileSync(pluginConfig, limited)
    await runCommand('xauth reload', 'XAuth configuration reloaded.')
    const first = await Player.join('Alice')
    try {
      await Player.expectRefused('Grace', 'Connection limit exceeded for your IP address.')
    } finally {
      await first.quit()
      fs.writeFileSync(pluginConfig, original)
      await runCommand('xauth reload', 'XAuth configuration reloaded.')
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
