// The end-to-end scenarios. They run in order against one server and one xauthd database.
const { Player } = require('./harness')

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
