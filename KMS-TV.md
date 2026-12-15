# KMS TV pour Samsung (Tizen)

Version KMS de [TizenTube](https://github.com/reisxd/TizenTube) (GPL-3.0) : nom, logo et couleurs KMS,
saut des sponsors (SponsorBlock) et DeArrow désactivés, pas de vérification de mise à jour TizenTube.

- Script injecté (mis à jour à chaque ouverture de l'appli) : https://vander185.github.io/kms/tizen/userScript.js
- Appli à installer : https://vander185.github.io/kms/tizen/KMS_TV_Samsung.wgt (installation avec Apps2Samsung)

## Construire
- Script : `cd mods && npm install && npx rollup -c rollup.config.js` → `dist/userScript.js`
- Service : `cd standalone/service && npm install && npm run build`
- Paquet : zip du dossier `standalone` (sans node_modules) renommé en `.wgt` ; Apps2Samsung le signe à l'installation.
