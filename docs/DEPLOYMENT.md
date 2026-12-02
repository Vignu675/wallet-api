# Deployment guide (publish to GitHub, deploy on Render)

These are the steps only the repository owner can do (they need your accounts). Nothing here
asks you to put a secret in a file or paste one into a chat.

**Why Render?** It runs a Docker image straight from a GitHub repo, offers a free web service and a
free Postgres database, can create both from one `render.yaml` file, and does not need a credit card to
start (verify on their pricing page when you sign up: free tiers change). Free-tier trade-offs:
the service **sleeps after ~15 minutes idle** (the first request afterwards takes about a minute to wake it),
and the free Postgres is **time-limited** (historically about 30 days, so check the current terms).

## 0. Before you push: check what you are about to publish

```bash
git status                      # clean working tree
git log --format='%an <%ae>'    # author lines you are happy to make public
git grep -n -i -E "password|secret|api[_-]?key" -- . ':!docs' ':!README.md' ':!*.example' ':!src/test'
ls .env 2>/dev/null             # must not be committed (it is git-ignored)
```

The commits so far use the placeholder identity `wallet-dev <wallet-dev@users.noreply.github.com>`.
To use your own, **before pushing**:

```bash
git config --local user.name  "Your Name"
git config --local user.email "<id>+<username>@users.noreply.github.com"   # GitHub Settings > Emails shows yours
# optional: rewrite the existing commits' author to match
git rebase -r --root --exec 'git commit --amend --no-edit --reset-author'
```

## 1. Create the GitHub repository (personal account)

1. Sign in at https://github.com with your **personal** account (not a work account).
2. Click **+** (top right) > **New repository**.
3. Name it `wallet-api`. Choose **Public** (reviewers need to read it). Do **not** tick "Add a README",
   ".gitignore" or a licence. The repository must start empty.
4. Click **Create repository**, then copy the HTTPS URL it shows.
5. In this project folder:

```bash
git branch -M main
git remote add origin https://github.com/<your-username>/wallet-api.git
git push -u origin main
```

GitHub will ask you to sign in. Use a Personal Access Token as the password
(GitHub > Settings > Developer settings > Personal access tokens > Fine-grained tokens >
repository access: only `wallet-api`, permission: Contents = Read and write), or `gh auth login`
if you use the GitHub CLI with your personal account.

6. Open the **Actions** tab. The "CI" workflow should start by itself and go green (it runs `./mvnw verify`).

## 2. Generate a demo API key (on your machine)

```bash
openssl rand -hex 24
```

Copy the output. This is the key you will give reviewers. Treat it like a password: do not commit it
and do not paste it into any chat. You will paste it into Render's dashboard in the next step.

## 3. Deploy on Render

1. Sign up at https://render.com with **Sign in with GitHub** (personal account) and allow access to
   the `wallet-api` repository.
2. Dashboard > **New +** > **Blueprint**.
3. Select the `wallet-api` repository and click **Connect**. Render reads `render.yaml` and shows
   two resources: the `wallet-api` web service and the `wallet-db` Postgres database.
4. It will ask for the value of **WALLET_API_KEYS**. Paste the key from step 2. (Several keys can be
   given separated by commas, for example one per reviewer.)
5. Click **Apply**. The first build takes roughly 5 to 10 minutes (it builds the Docker image).
6. When the service shows **Live**, open its URL (`https://wallet-api-xxxx.onrender.com`).

## 4. Check it works

```bash
BASE=https://<your-service>.onrender.com
curl -s $BASE/actuator/health                                   # {"status":"UP"} (may take ~1 min if asleep)
curl -s -o /dev/null -w '%{http_code}\n' $BASE/api/v1/accounts/00000000-0000-0000-0000-000000000000   # 401 (no key)
```

Then open `$BASE/swagger-ui.html`, click **Authorize**, enter your key, and try the endpoints.

## 5. Finish the README

Replace the `LIVE_URL_PLACEHOLDER` values in `README.md` with your real URL, commit and push.
Give the reviewers the URL and the API key through a private channel (for example, the email you
submit with), never in the repository.

## Rotating or revoking a key

Render dashboard > `wallet-api` > **Environment** > edit `WALLET_API_KEYS` > Save. The service
restarts with the new list. Removing a key from the list revokes it immediately.

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| Every `/api` call returns 401 | `WALLET_API_KEYS` is empty or the header is not `X-API-Key` |
| Service fails to start, logs mention `DATABASE_URL` | The database is not yet ready, or the service and database are in different regions (both must be `singapore` as in `render.yaml`) |
| First request takes ~1 minute | Free tier waking from sleep |
| Data disappeared after weeks | The free Postgres expired; create a new one or upgrade |
