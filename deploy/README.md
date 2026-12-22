# Running the app on a server

Two servers in the EU, test and production, that share nothing: not the database, passwords, keys or data. Real client
data is never copied to test.

| | Test | Production |
| --- | --- | --- |
| `ELAN_ACCESS` | `locked`: one password in front of everything | `open` |
| `SPRING_PROFILES_ACTIVE` | `dev,testserver`: trial messages; add `demo` for invented data | not set |
| New version | by itself, after the tests pass on `main` | by hand, only one that has run on test |
| Backups | none needed | required, `deploy.sh` refuses without them |

Each server runs three containers (`compose.yml`): Caddy with the pages and HTTPS, the app, and PostgreSQL, which is
not reachable from outside.

## A new server

1. Point the domain to the server (A record, and AAAA if it has IPv6).
2. Make an SSH key only for the deployment: `ssh-keygen -t ed25519 -N '' -f elan-test`.
3. Copy `setup-server.sh` to the server and run it as root with the public key: `./setup-server.sh "$(cat elan-test.pub)"`.
4. As the user `deploy`, create `/opt/elan/.env` from `server.env.example`, and `chmod 600` it.
5. In GitHub, Settings > Secrets and variables > Actions, add for test (for production the same with `PRODUCTION_`):
   - `TEST_SSH_HOST`: domain or address of the server
   - `TEST_SSH_KEY`: the private key from step 2
   - `TEST_SSH_KNOWN_HOSTS`: output of `ssh-keyscan -t ed25519 <host>`; compare it with
     `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` on the server
6. For the test server, add the repository **variable** `TEST_SERVER_READY` with the value `true`. The next push to `main`
   goes there.

## Production

Actions > Production > Run workflow. Before the new version starts, the database is backed up. When the version does not
answer within four minutes, the previous one is started again and the workflow fails. The database stays as the new
version left it, so a migration must keep working with the previous version: add first, remove in a later version.

Whoever can push to the repository can also start this workflow.

## Backups (production)

`backup.sh` runs every night at 01:30 UTC and before every new version. It encrypts the copy with a public key and sends it
to storage at another provider.

1. On your own computer: `age-keygen -o elan-backup.key`. Keep that file in two safe places, never on the server.
   **Without it no backup can be read.**
2. Put the public key (`age1...`) into `ELAN_BACKUP_KEY`.
3. Describe the storage in `/opt/elan/rclone.conf` (`rclone config --config /opt/elan/rclone.conf`, then `chmod 600`) and
   set `ELAN_BACKUP_TARGET`, for example `store:elan-backups/production`.
4. Set `ELAN_BACKUP_PING` to a monitoring service that warns when the call does not come. Otherwise nobody notices that
   backups have stopped.

To restore, or to rehearse it, on a server with an **empty** database:
`./restore.sh elan-….dump.age elan-backup.key`, then delete the key from that server. Do this before the first real client
is entered and a few times a year.

## Watching it

`https://<domain>/health` answers `{"status":"UP"}` on the production server as long as the app and its database work.
Let a monitoring service ask every few minutes.
