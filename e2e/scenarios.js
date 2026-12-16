// The end-to-end scenarios. They run in order against one server and one xauthd database.
const fs = require('fs')
const { Player, waitFor } = require('./harness')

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

async function register(player) {
  await player.expect('Please register with /register')
  player.send('/register Secret123 Secret123')
  await player.expect('You have successfully registered!')
}

async function withConfig({ pluginConfig, runCommand }, from, to, test) {
  const original = fs.readFileSync(pluginConfig, 'utf8')
  const changed = original.replace(from, to)
  if (changed === original) throw new Error(`Expected "${from}" in ${pluginConfig}`)
  try {
    fs.writeFileSync(pluginConfig, changed)
    await runCommand('xauth reload', 'XAuth configuration reloaded.')
    await test()
  } finally {
    fs.writeFileSync(pluginConfig, original)
    await runCommand('xauth reload', 'XAuth configuration reloaded.')
  }
}

module.exports = {
  'a new player is restricted until they register': async ({ runCommand }) => {
    const player = await Player.join('Alice')
    let witness
    try {
      witness = await Player.join('ChatWitness')
      await register(witness)
      await player.expect('Please register with /register')
      player.send('hello before auth')
      await player.expect('You must log in to chat.')
      await runCommand('say chat check ready', 'chat check ready')
      await witness.expect('chat check ready')
      if (witness.messages.some(line => line.includes('hello before auth'))) {
        throw new Error('Unauthenticated chat reached another player')
      }
      player.send('/help')
      await player.expect('You must log in to use this command.')
      player.send('/register Secret123 Wrong123')
      await player.expect('Passwords do not match.')
      player.send('chat after mismatch')
      await player.expect('You must log in to chat.')
      player.send('/register Secret123 Secret123')
      await player.expect('You have successfully registered!')
      player.send('hello after auth')
      await witness.expect('<Alice> hello after auth')
    } finally {
      await Promise.all([witness?.quit(), player.quit()])
    }
  },

  'a returning player logs in automatically, logs out, and logs in with a password': async () => {
    const first = await Player.join('Returning')
    try {
      await register(first)
    } finally {
      await first.quit()
    }
    const player = await Player.join('Returning')
    try {
      await player.expect('You have been automatically logged in.')
      player.send('/logout')
      await player.expect('You have been logged out.')
      await player.expect('Please log in with /login')
      player.send('hello after logout')
      await player.expect('You must log in to chat.')
      player.send('/login Nope999')
      await player.expect('Incorrect password.')
      player.send('chat after wrong password')
      await player.expect('You must log in to chat.')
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

  'unauthenticated players and other players cannot see each other in the player list': async ({ runCommand }) => {
    const observer = await Player.join('Observer')
    let carol
    try {
      await register(observer)
      carol = await Player.join('Carol')
      await carol.expect('Please register with /register')
      // Both clients must process a later server packet before we inspect their player lists.
      const marker = 'visibility check ready'
      await runCommand(`say ${marker}`, marker)
      await Promise.all([observer.expect(marker), carol.expect(marker)])
      if (observer.sees('Carol')) throw new Error('Observer sees Carol before Carol registers')
      if (carol.sees('Observer')) throw new Error('Carol sees Observer before registering')

      carol.send('/register Secret123 Secret123')
      await carol.expect('You have successfully registered!')
      await waitFor(() => observer.sees('Carol') && carol.sees('Observer'), 5000, 'Observer and Carol to see each other')
    } finally {
      await Promise.all([carol?.quit(), observer.quit()])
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
      await player.expectAt(5.5, 7.5, -62)
      player.send('/logout')
      await player.expect('You have been logged out.')
      await player.expect('Please log in with /login')
      await player.expectAt(128.5, 128.5)
      player.send('/login Secret123')
      await player.expect('You have successfully logged in!')
      await player.expectAt(5.5, 7.5, -62)
    } finally {
      await player.quit()
    }
  },

  'too many wrong passwords lock the account on xauthd': async ({ runCommand }) => {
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
      await runCommand('xauth lookup Mallory', 'Failed Attempts: 5')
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
      player.send('/login Secret123')
      await player.expect('You have successfully logged in!')
    } finally {
      await player.quit()
    }
  },

  'console admin commands look up players and end sessions': async ({ runCommand }) => {
    const target = await Player.join('AdminTarget')
    try {
      await register(target)
      await runCommand('xauth status list', '- AdminTarget: Authenticated')
      await runCommand('xauth lookup AdminTarget', 'Failed Attempts: 0')
      await runCommand('xauth lookup Nobody', 'Player is not registered.')

      await runCommand('xauth status end AdminTarget', 'Session for player AdminTarget has been ended.')
      await target.expect('Your session has been ended by an administrator.')
      await target.expect('Please log in with /login')
      await runCommand('xauth status list', '- AdminTarget: Unauthenticated')
      target.send('/login BadPassword')
      await target.expect('Incorrect password.')
      await runCommand('xauth lookup AdminTarget', 'Failed Attempts: 1')
      target.send('/login Secret123')
      await target.expect('You have successfully logged in!')

      await runCommand('xauth forcepass AdminTarget', 'Player AdminTarget will be forced to change their password on next login.')
      await target.expectKick('You must change your password.', 10000)
    } finally {
      await target.quit()
    }
  },

  'players are kicked while xauthd is down and can join after it restarts': async ({ startXauthd, stopXauthd, waitForStream }) => {
    await stopXauthd()
    try {
      await Player.expectRefused('Frank', 'Authentication service is temporarily unavailable.', 20000)
    } finally {
      await startXauthd()
      await waitForStream()
    }

    const player = await Player.join('Frank')
    try {
      await register(player)
    } finally {
      await player.quit()
    }
  },

  'a second player from the same IP is refused when max_joins_per_ip is 1': async (context) => {
    await withConfig(context, 'max_joins_per_ip: 0', 'max_joins_per_ip: 1', async () => {
      const first = await Player.join('First')
      try {
        await first.expect('Please register with /register')
        await Player.expectRefused('Grace', 'Connection limit exceeded for your IP address.')
      } finally {
        await first.quit()
      }
      const next = await Player.join('Grace')
      try {
        await next.expect('Please register with /register')
      } finally {
        await next.quit()
      }
    })
  },

  'a player who does not log in is kicked after the timeout': async (context) => {
    await withConfig(context, 'login-timeout: 30', 'login-timeout: 5', async () => {
      const start = performance.now()
      const player = await Player.join('Idle')
      try {
        await player.expect('Please register with /register')
        await player.expectKick('You took too long to log in.', 10000)
        const elapsed = player.kickedAt - start
        if (elapsed < 4800) throw new Error(`Idle was kicked too early after ${elapsed.toFixed()} ms`)
      } finally {
        await player.quit()
      }
    })
  },
}
