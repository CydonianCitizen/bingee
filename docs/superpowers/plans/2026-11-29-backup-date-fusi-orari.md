# Piano di implementazione · Ripristino delle date di visione tra fusi orari

**Obiettivo.** Un backup valido esportato a Kiritimati deve poter essere ripristinato nello stesso istante a Honolulu conservando esattamente la data personale di film e serie. Il criterio vale per anteprima e successiva conferma del ripristino.

**Origine.** Primo rilievo dell’audit del 29 novembre 2026, riprodotto su film con il codec v3. In `BackupValidation.kt` le due collezioni di progressi confrontano ciascuna `watchedDate` con il giorno locale del dispositivo che importa. Basta una data respinta per rendere inutilizzabile l’intero backup.

**Vincoli.** Kotlin e java.time già presenti. Conservare Room 9, i formati JSON v1/v2/v3, la validazione prima della scrittura, il restore transazionale e il limite locale “oggi” dell’editor. Il campo interessato è la data civile personale. I timestamp degli episodi e le date di uscita seguono le regole esistenti.

## Regola di accettazione

1. Accettare una data assente o precedente/uguale a oggi nel fuso del ripristino, come già avviene.
2. Per una data successiva a oggi, calcolare il primo istante in cui quel giorno civile poteva essere iniziato, cioè la mezzanotte della data a UTC+14. Accettare se quell’istante è precedente o uguale **sia** a `document.exportedAt` **sia** all’istante del ripristino. Altrimenti restituire `BackupFailureKind.VALIDATION`.
3. Copiare la data originale nel piano validato. UTC+14 serve solo per il confronto, perché il backup non registra il fuso d’origine.

Questa scelta ammette la finestra strettamente necessaria anche se il file dichiara un export nel 2099. Un timestamp di export inattendibile, da solo, non causa il rifiuto di date storiche già accettate. Confrontare la mezzanotte della data con gli istanti evita anche di convertire in data locale un valore estremo di `exportedAt`.

## Passi di implementazione

- [ ] **Riprodurre prima della modifica.** In `app/src/test/java/com/cydoniancitizen/bingee/data/importexport/BackupValidatorTest.kt`, costruire un documento v3 con film e serie visti il 29 novembre. Usare l’istante fisso `2026-11-28T10:00:00Z` per export e restore. Verificare che corrisponda al 29 a Pacific/Kiritimati e al 28 a Pacific/Honolulu. Passare il documento attraverso il codec, validarlo a destinazione e verificare entrambe le date nel piano. Eseguire il comando JVM sotto e osservare il rifiuto con il codice iniziale.
- [ ] **Fissare i confini.** Nello stesso test file, verificare il rifiuto per film e serie separatamente. Alla mezzanotte UTC+14 il 29 diventa valido; un nanosecondo prima deve fallire sia con export anticipato e restore puntuale, sia con restore anticipato ed export dichiarato nel 2099. Il 30 deve fallire al medesimo istante del caso positivo. Con un export vecchio conservare il comportamento esistente per date locali odierne, passate e assenti. Mantenere la regressione sulle date personali antecedenti a una data di uscita corretta dal provider.
- [ ] **Applicare la regola una volta sola.** In `app/src/main/java/com/cydoniancitizen/bingee/data/importexport/BackupValidation.kt` estendere la firma a `validate(document: BackupDocument, today: LocalDate, now: Instant)`. Calcolare `minOf(document.exportedAt, now)` una volta per documento. Usare lo stesso predicato per film e serie, confrontando per le sole date oltre oggi `date.atStartOfDay().toInstant(ZoneOffset.ofHours(14))` con tale limite. In `feature/settings/BackupViewModel.kt` campionare una volta `clock.instant()` e derivare da quell’istante il giorno in `ZoneId.systemDefault()`, coerente con il fuso usato da CalendarDateSource. Passare i due valori al validatore sul dispatcher già previsto. Questo evita due letture dell’orologio a cavallo della mezzanotte.
- [ ] **Aggiornare i chiamanti e verificare la persistenza.** Usare istanti di test espliciti e coerenti nei chiamanti individuati da `rg -n 'BackupValidator.validate' app/src`, compresi BackupJsonCodecTest, BackupDataStoreTest, BackupViewModelTest e GenreStatisticsPipelineTest. In BackupDataStoreTest riusare il database di prova e il percorso validazione → preview → restore per rileggere entrambe le date e verificarne l’uguaglianza al 29. Conservare le prove di compatibilità delle fixture v1/v2/v3 e del rifiuto prima della transazione.
- [ ] **Documentare e verificare.** In `docs/backup-format-v3.md` descrivere la regola con l’esempio Honolulu/Kiritimati e precisare che si applica al restore dei formati supportati. Riesaminare il diff con Ponytail concentrandosi sul riuso del predicato e sull’assenza di modifiche a schema ed editor.

## Verifica prevista su Windows

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*BackupValidatorTest' --tests '*BackupJsonCodecTest'
.\gradlew.bat spotlessCheck testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

Sul dispositivo di test isolato eseguire BackupDataStoreTest e BackupViewModelTest con il runner strumentale del progetto. Registrare dispositivo/API, conteggi ed eventuali casi non eseguiti. Il criterio di chiusura è la rilettura delle due date identiche all’originale insieme al rifiuto dei casi oltre soglia e al superamento dei gate. Il fuso della prova viene simulato con istanti e zone espliciti, senza cambiare l’orologio del dispositivo personale.
