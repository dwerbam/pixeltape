package com.dwerbam.pixeltape.ui

/** Idiomas de la interfaz (persistidos en ConfigStore.language). */
enum class AppLang(val code: String, val nativeName: String) {
    EN("en", "English"),
    ES("es", "Español"),
    IT("it", "Italiano"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    PT("pt", "Português");

    companion object {
        fun fromCode(code: String?): AppLang =
            entries.firstOrNull { it.code.equals(code, true) } ?: EN
    }
}

private fun pick(lang: AppLang, en: String, es: String, it: String, fr: String, de: String, pt: String): String =
    when (lang) {
        AppLang.EN -> en
        AppLang.ES -> es
        AppLang.IT -> it
        AppLang.FR -> fr
        AppLang.DE -> de
        AppLang.PT -> pt
    }

/** Textos en 6 idiomas; claves s_* en los seis a la vez. */
class Strings(val lang: AppLang) {
    val s_appName = "PIXEL TAPE"
    val s_online get() = pick(lang, "ONLINE", "ONLINE", "ONLINE", "EN LIGNE", "ONLINE", "ONLINE")

    val s_tabPlay get() = pick(lang, "PLAY", "PLAY", "RIPRODUCI", "LECTURE", "ABSPIELEN", "REPRODUZIR")
    val s_tabExplore get() = pick(lang, "EXPLORE", "EXPLORAR", "ESPLORA", "EXPLORER", "ERKUNDEN", "EXPLORAR")
    val s_tabLocal get() = pick(lang, "LOCAL", "LOCAL", "LOCALE", "LOCAL", "LOKAL", "LOCAL")
    val s_tabSettings get() = pick(lang, "SETTINGS", "AJUSTES", "IMPOSTAZIONI", "RÉGLAGES", "EINSTELLUNGEN", "AJUSTES")
    val s_songs get() = pick(lang, "songs", "canciones", "brani", "titres", "Titel", "músicas")
    val s_up get() = pick(lang, "Up", "Subir", "Su", "Monter", "Nach oben", "Subir")
    val s_refresh get() = pick(lang, "Refresh", "Actualizar", "Aggiorna", "Actualiser", "Aktualisieren", "Atualizar")
    val s_searchInExplore get() = pick(lang, "Search in EXPLORE", "Buscar en EXPLORAR", "Cerca in ESPLORA", "Rechercher dans EXPLORER", "In ERKUNDEN suchen", "Buscar em EXPLORAR")
    val s_searchInLocal get() = pick(lang, "Search in LOCAL", "Buscar en LOCAL", "Cerca in LOCALE", "Rechercher dans LOCAL", "In LOKAL suchen", "Buscar em LOCAL")
    val s_closeSearch get() = pick(lang, "Close search", "Cerrar búsqueda", "Chiudi ricerca", "Fermer la recherche", "Suche schließen", "Fechar pesquisa")
    val s_clearSearch get() = pick(lang, "Clear search", "Limpiar búsqueda", "Cancella ricerca", "Effacer la recherche", "Suche löschen", "Limpar pesquisa")
    val s_search get() = pick(lang, "Search…", "Buscar…", "Cerca…", "Rechercher…", "Suchen…", "Pesquisar…")
    val s_searchAlbumSong get() = pick(lang, "Search album/song…", "Buscar álbum/canción…", "Cerca album/brano…", "Rechercher album/titre…", "Album/Titel suchen…", "Pesquisar álbum/música…")
    val s_loading get() = pick(lang, "Loading", "Cargando", "Caricamento", "Chargement", "Laden", "Carregando")
    val s_connectingPlayer get() = pick(lang, "Connecting player…", "Conectando reproductor…", "Connessione al lettore…", "Connexion au lecteur…", "Player wird verbunden…", "Conectando reprodutor…")

    val s_nowPlaying get() = pick(lang, "♪ NOW PLAYING", "♪ NOW PLAYING", "♪ ORA IN RIPRODUZIONE", "♪ EN COURS DE LECTURE", "♪ LÄUFT JETZT", "♪ A TOCAR")
    val s_noCassette get() = pick(lang, "— NO CASSETTE —", "— SIN CASSETTE —", "— SENZA CASSETTA —", "— PAS DE CASSETTE —", "— KEINE KASSETTE —", "— SEM CASSETE —")
    val s_shuffle get() = pick(lang, "⇄ SHUFFLE", "⇄ SHUFFLE", "⇄ RANDOM", "⇄ ALÉATOIRE", "⇄ ZUFALL", "⇄ ALEATÓRIO")
    val s_repeat get() = pick(lang, "REPEAT", "REPEAT", "RIPETI", "RÉPÉTER", "WIEDERHOLEN", "REPETIR")
    val s_repeatOff get() = pick(lang, "OFF", "OFF", "OFF", "OFF", "AUS", "OFF")
    val s_repeatAll get() = pick(lang, "ALL", "ALL", "TUTTI", "TOUT", "ALLE", "TUDO")
    val s_repeatOne get() = pick(lang, "ONE", "ONE", "UNO", "UN", "EINS", "UM")
    val s_sleepTimer get() = pick(lang, "🌙 Sleep", "🌙 Dormir", "🌙 Sonno", "🌙 Sommeil", "🌙 Schlaf", "🌙 Dormir")
    val s_sleepOff get() = pick(lang, "Off (cancel)", "Off (cancelar)", "Off (annulla)", "Off (annuler)", "Aus (abbrechen)", "Off (cancelar)")
    val s_sleepEndOfTrack get() = pick(lang, "End of track", "Fin del tema", "Fine brano", "Fin de la piste", "Titelende", "Fim da faixa")
    val s_sleepEndOfQueue get() = pick(lang, "End of queue", "Fin de la cola", "Fine coda", "Fin de la file", "Warteschlangenende", "Fim da fila")
    val s_sleepSet get() = pick(lang, "🌙 Sleep timer set", "🌙 Temporizador activado", "🌙 Timer sonno attivo", "🌙 Minuteur activé", "🌙 Schlaf-Timer aktiv", "🌙 Temporizador ativo")
    val s_sort get() = pick(lang, "⇅ Sort & filter", "⇅ Ordenar y filtrar", "⇅ Ordina e filtra", "⇅ Trier et filtrer", "⇅ Sortieren & filtern", "⇅ Ordenar e filtrar")
    val s_sortName get() = pick(lang, "Name", "Nombre", "Nome", "Nom", "Name", "Nome")
    val s_sortSize get() = pick(lang, "Size", "Tamaño", "Dimensione", "Taille", "Größe", "Tamanho")
    val s_sortDate get() = pick(lang, "Date added (local)", "Fecha de alta (local)", "Data di aggiunta (locale)", "Date d'ajout (local)", "Hinzugefügt (lokal)", "Data de adição (local)")
    val s_sortAsc get() = pick(lang, "Ascending ↑", "Ascendente ↑", "Crescente ↑", "Croissant ↑", "Aufsteigend ↑", "Crescente ↑")
    val s_sortDesc get() = pick(lang, "Descending ↓", "Descendente ↓", "Decrescente ↓", "Décroissant ↓", "Absteigend ↓", "Decrescente ↓")
    val s_filterAll get() = pick(lang, "All types", "Todos los tipos", "Tutti i tipi", "Tous les types", "Alle Typen", "Todos os tipos")
    val s_filterAudio get() = pick(lang, "Audio only", "Solo audio", "Solo audio", "Audio seulement", "Nur Audio", "Só áudio")
    val s_filterFolders get() = pick(lang, "Folders only", "Solo carpetas", "Solo cartelle", "Dossiers seulement", "Nur Ordner", "Só pastas")
    val s_filterImages get() = pick(lang, "Images only", "Solo imágenes", "Solo immagini", "Images seulement", "Nur Bilder", "Só imagens")
    val s_filterLists get() = pick(lang, "Playlists (.m3u)", "Listas (.m3u)", "Playlist (.m3u)", "Listes de lecture (.m3u)", "Playlists (.m3u)", "Listas (.m3u)")

    val s_empty get() = pick(lang, "Empty.", "Vacío.", "Vuoto.", "Vide.", "Leer.", "Vazio.")
    val s_noSourcesAdd get() = pick(lang, "No sources. Add one in SETTINGS.", "Sin fuentes. Añade una en AJUSTES.", "Nessuna sorgente. Aggiungine una in IMPOSTAZIONI.", "Aucune source. Ajoutez-en une dans RÉGLAGES.", "Keine Quellen. Fügen Sie eine in EINSTELLUNGEN hinzu.", "Sem fontes. Adicione uma em AJUSTES.")
    val s_folder get() = pick(lang, "folder", "carpeta", "cartella", "dossier", "Ordner", "pasta")
    val s_downloadAlbum get() = pick(lang, "Download album", "Descargar álbum", "Scarica album", "Télécharger l'album", "Album herunterladen", "Baixar álbum")
    val s_saved get() = pick(lang, "Saved", "Guardada", "Salvato", "Enregistré", "Gespeichert", "Salvo")
    val s_savedFolder get() = pick(lang, "✔ Saved", "✔ Guardada", "✔ Salvata", "✔ Enregistré", "✔ Gespeichert", "✔ Salvo")
    val s_partlySavedFolder get() = pick(lang, "Partly saved", "Parcialmente guardada", "Parzialmente salvata", "Partiellement enregistré", "Teilweise gespeichert", "Parcialmente salvo")
    val s_inQueue get() = pick(lang, "In queue", "En cola", "In coda", "En file", "In Warteschlange", "Na fila")
    val s_save get() = pick(lang, "Save", "Guardar", "Salva", "Enregistrer", "Speichern", "Guardar")
    val s_unsupportedFormatPrefix get() = pick(lang, "⚠ Unsupported format: .", "⚠ Formato no soportado: .", "⚠ Formato non supportato: .", "⚠ Format non pris en charge : .", "⚠ Nicht unterstütztes Format: .", "⚠ Formato não suportado: .")
    val s_folderNoAudio get() = pick(lang, "⚠ Folder contains no audio.", "⚠ La carpeta no contiene audio.", "⚠ La cartella non contiene audio.", "⚠ Le dossier ne contient pas d'audio.", "⚠ Der Ordner enthält kein Audio.", "⚠ A pasta não contém áudio.")
    val s_playlistNoSongs get() = pick(lang, "⚠ Playlist contains no playable songs.", "⚠ La lista no contiene canciones reproducibles.", "⚠ La playlist non contiene brani riproducibili.", "⚠ La playlist ne contient aucun titre lisible.", "⚠ Die Playlist enthält keine abspielbaren Titel.", "⚠ A playlist não contém músicas reproduzíveis.")
    val s_albumQueuedPrefix get() = pick(lang, "⬇ Album queued: ", "⬇ Álbum en cola: ", "⬇ Album in coda: ", "⬇ Album en file : ", "⬇ Album in Warteschlange: ", "⬇ Álbum na fila: ")
    val s_alreadyQueued get() = pick(lang, "Already in queue or saved.", "Ya está en la cola o guardado.", "Già in coda o salvato.", "Déjà en file ou enregistré.", "Bereits in Warteschlange oder gespeichert.", "Já está na fila ou salvo.")
    val s_folderDownloadFailed get() = pick(lang, "Could not download folder.", "No se pudo descargar la carpeta.", "Impossibile scaricare la cartella.", "Impossible de télécharger le dossier.", "Ordner konnte nicht heruntergeladen werden.", "Não foi possível baixar a pasta.")
    val s_cover get() = pick(lang, "Cover", "Portada", "Copertina", "Pochette", "Cover", "Capa")
    val s_deckCover get() = pick(lang, "🖼 COVER", "🖼 PORTADA", "🖼 COPERTINA", "🖼 POCHETTE", "🖼 COVER", "🖼 CAPA")
    val s_deckCassette get() = pick(lang, "📼 CASSETTE", "📼 CASSETTE", "📼 CASSETTA", "📼 CASSETTE", "📼 KASSETTE", "📼 CASSETE")
    val s_viewCover get() = pick(lang, "View cover", "Ver portada", "Visualizza copertina", "Voir la pochette", "Cover anzeigen", "Ver capa")
    val s_close get() = pick(lang, "Close", "Cerrar", "Chiudi", "Fermer", "Schließen", "Fechar")
    val s_upNext get() = pick(lang, "UP NEXT", "A CONTINUACIÓN", "SUCCESSIVAMENTE", "À SUIVRE", "ALS NÄCHSTES", "A SEGUIR")
    val s_emptyPlayQueue get() = pick(lang, "Queue empty. Add tracks from EXPLORE or LOCAL.", "Cola vacía. Añade temas desde EXPLORAR o LOCAL.", "Coda vuota. Aggiungi brani da ESPLORA o LOCALE.", "File vide. Ajoutez des titres depuis EXPLORER ou LOCAL.", "Warteschlange leer. Füge Titel aus ERKUNDEN oder LOKAL hinzu.", "Fila vazia. Adicione faixas em EXPLORAR ou LOCAL.")
    val s_addToPlayQueue get() = pick(lang, "Add to play queue", "Añadir a la cola", "Aggiungi alla coda", "Ajouter à la file", "Zur Wiedergabeliste hinzufügen", "Adicionar à fila")
    val s_addedToPlayQueue get() = pick(lang, "Added to play queue", "Añadido a la cola", "Aggiunto alla coda", "Ajouté à la file", "Zur Wiedergabeliste hinzugefügt", "Adicionado à fila")
    val s_playNow get() = pick(lang, "Play now", "Reproducir ahora", "Riproduci ora", "Lire maintenant", "Jetzt abspielen", "Reproduzir agora")
    val s_playNext get() = pick(lang, "Play next", "Reproducir a continuación", "Riproduci successivo", "Lire ensuite", "Als Nächstes abspielen", "Reproduzir a seguir")
    val s_addedNext get() = pick(lang, "Will play next", "Sonará a continuación", "Suonerà subito dopo", "Sera lu ensuite", "Wird als Nächstes gespielt", "Tocará a seguir")
    val s_folderToQueue get() = pick(lang, "Add folder to queue", "Añadir carpeta a la cola", "Aggiungi cartella alla coda", "Ajouter le dossier à la file", "Ordner zur Warteschlange hinzufügen", "Adicionar pasta à fila")
    val s_addedFolderToQueue get() = pick(lang, "Folder added to queue", "Carpeta añadida a la cola", "Cartella aggiunta alla coda", "Dossier ajouté à la file", "Ordner zur Warteschlange hinzugefügt", "Pasta adicionada à fila")
    val s_moreActions get() = pick(lang, "More actions", "Más acciones", "Altre azioni", "Plus d'actions", "Weitere Aktionen", "Mais ações")
    val s_moveUp get() = pick(lang, "Move up", "Subir", "Sposta su", "Monter", "Nach oben", "Mover para cima")
    val s_moveDown get() = pick(lang, "Move down", "Bajar", "Sposta giù", "Descendre", "Nach unten", "Mover para baixo")
    val s_removeFromPlayQueue get() = pick(lang, "Remove from queue", "Quitar de la cola", "Rimuovi dalla coda", "Retirer de la file", "Aus der Warteschlange entfernen", "Remover da fila")
    val s_clearPlayQueue get() = pick(lang, "Clear queue", "Vaciar cola", "Svuota coda", "Vider la file", "Warteschlange leeren", "Limpar fila")

    val s_queue get() = pick(lang, "⬇ QUEUE", "⬇ COLA", "⬇ CODA", "⬇ FILE", "⬇ WARTESCHLANGE", "⬇ FILA")
    val s_downloading get() = pick(lang, "downloading", "descargando", "scaricamento", "téléchargement", "wird heruntergeladen", "baixando")
    val s_queued get() = pick(lang, "queued", "En cola", "in coda", "en file", "wartet", "na fila")
    val s_paused get() = pick(lang, "paused", "pausado", "in pausa", "en pause", "pausiert", "pausado")
    val s_errors get() = pick(lang, "errors", "errores", "errori", "erreurs", "Fehler", "erros")
    val s_done get() = pick(lang, "done", "hecho", "completato", "terminé", "fertig", "feito")
    val s_andMore get() = pick(lang, "more…", "más…", "altri…", "autres…", "weitere…", "mais…")
    val s_pauseBtn get() = pick(lang, "❚❚ PAUSE", "❚❚ PAUSA", "❚❚ PAUSA", "❚❚ PAUSE", "❚❚ PAUSE", "❚❚ PAUSAR")
    val s_cancel get() = pick(lang, "✖ CANCEL", "✖ CANCELAR", "✖ ANNULLA", "✖ ANNULER", "✖ ABBRECHEN", "✖ CANCELAR")
    val s_resume get() = pick(lang, "▶ RESUME", "▶ SEGUIR", "▶ RIPRENDI", "▶ REPRENDRE", "▶ FORTSETZEN", "▶ CONTINUAR")
    val s_remove get() = pick(lang, "✖ REMOVE", "✖ QUITAR", "✖ RIMUOVI", "✖ RETIRER", "✖ ENTFERNEN", "✖ REMOVER")
    val s_hide get() = pick(lang, "HIDE", "OCULTAR", "NASCONDI", "MASQUER", "AUSBLENDEN", "OCULTAR")
    val s_nothingSaved get() = pick(lang, "Nothing saved.", "Nada guardado.", "Nulla di salvato.", "Rien d'enregistré.", "Nichts gespeichert.", "Nada salvo.")
    val s_noResults get() = pick(lang, "No results.", "Sin resultados.", "Nessun risultato.", "Aucun résultat.", "Keine Ergebnisse.", "Sem resultados.")
    val s_results get() = pick(lang, "result(s)", "resultado(s)", "risultato/i", "résultat(s)", "Ergebnis(se)", "resultado(s)")
    val s_delete get() = pick(lang, "Delete", "Borrar", "Elimina", "Supprimer", "Löschen", "Excluir")
    val s_deleteAllLocal get() = pick(lang, "🗑 DELETE ALL LOCAL", "🗑 BORRAR TODO LO LOCAL", "🗑 ELIMINA TUTTO IL LOCALE", "🗑 SUPPRIMER TOUT LE LOCAL", "🗑 ALLES LOKALE LÖSCHEN", "🗑 EXCLUIR TUDO LOCAL")
    val s_allDeletedLocal get() = pick(lang, "🗑 All local content deleted.", "🗑 Todo borrado de LOCAL.", "🗑 Tutto il contenuto locale eliminato.", "🗑 Tout le contenu local a été supprimé.", "🗑 Alle lokalen Inhalte gelöscht.", "🗑 Todo o conteúdo local excluído.")
    val s_folderSuffix get() = pick(lang, " · 📁 folder", " · 📁 carpeta", " · 📁 cartella", " · 📁 dossier", " · 📁 Ordner", " · 📁 pasta")
    val s_playFolder get() = pick(lang, "Play folder", "Reproducir carpeta", "Riproduci cartella", "Lire le dossier", "Ordner abspielen", "Reproduzir pasta")
    val s_deletedPrefix get() = pick(lang, "🗑 Deleted: ", "🗑 Borrado: ", "🗑 Eliminato: ", "🗑 Supprimé : ", "🗑 Gelöscht: ", "🗑 Excluído: ")
    val s_folderDeletedPrefix get() = pick(lang, "🗑 Folder deleted: ", "🗑 Carpeta borrada: ", "🗑 Cartella eliminata: ", "🗑 Dossier supprimé : ", "🗑 Ordner gelöscht: ", "🗑 Pasta excluída: ")

    val s_sources get() = pick(lang, "SOURCES", "FUENTES", "SORGENTI", "SOURCES", "QUELLEN", "FONTES")
    val s_noSources get() = pick(lang, "No sources.", "Sin fuentes.", "Nessuna sorgente.", "Aucune source.", "Keine Quellen.", "Sem fontes.")
    val s_edit get() = pick(lang, "EDIT", "EDITAR", "MODIFICA", "MODIFIER", "BEARBEITEN", "EDITAR")
    val s_new get() = pick(lang, "＋ NEW", "＋ NUEVA", "＋ NUOVA", "＋ NOUVELLE", "＋ NEU", "＋ NOVA")
    val s_deleteAll get() = pick(lang, "DELETE ALL", "BORRAR TODO", "ELIMINA TUTTO", "TOUT SUPPRIMER", "ALLES LÖSCHEN", "EXCLUIR TUDO")
    val s_downloads get() = pick(lang, "DOWNLOADS", "DESCARGAS", "DOWNLOAD", "TÉLÉCHARGEMENTS", "DOWNLOADS", "DOWNLOADS")
    val s_internal get() = pick(lang, "Internal", "Interno", "Interno", "Interne", "Intern", "Interno")
    val s_folderChosenPrefix get() = pick(lang, "✔ Folder chosen: ", "✔ Carpeta elegida: ", "✔ Cartella scelta: ", "✔ Dossier choisi : ", "✔ Ordner gewählt: ", "✔ Pasta escolhida: ")
    val s_forget get() = pick(lang, "FORGET", "OLVIDAR", "DIMENTICA", "OUBLIER", "VERGESSEN", "ESQUECER")
    val s_deleted get() = pick(lang, "Deleted.", "Borrado.", "Eliminato.", "Supprimé.", "Gelöscht.", "Excluído.")
    val s_savedOk get() = pick(lang, "✔ Saved.", "✔ Guardada.", "✔ Salvato.", "✔ Enregistré.", "✔ Gespeichert.", "✔ Salvo.")
    val s_source get() = pick(lang, "SOURCE", "FUENTE", "SORGENTE", "SOURCE", "QUELLE", "FONTE")
    val s_name get() = pick(lang, "Name", "Nombre", "Nome", "Nom", "Name", "Nome")
    val s_url get() = pick(lang, "URL", "URL", "URL", "URL", "URL", "URL")
    val s_user get() = pick(lang, "User", "Usuario", "Utente", "Utilisateur", "Benutzer", "Usuário")
    val s_password get() = pick(lang, "Password", "Contraseña", "Password", "Mot de passe", "Passwort", "Senha")
    val s_initialFolder get() = pick(lang, "Initial folder", "Carpeta inicial", "Cartella iniziale", "Dossier initial", "Startordner", "Pasta inicial")
    val s_sftpHost get() = pick(lang, "SFTP host", "Host SFTP", "Host SFTP", "Hôte SFTP", "SFTP-Host", "Host SFTP")
    val s_port get() = pick(lang, "Port", "Puerto", "Porta", "Port", "Port", "Porta")
    val s_sftpUser get() = pick(lang, "SFTP user", "Usuario SFTP", "Utente SFTP", "Utilisateur SFTP", "SFTP-Benutzer", "Usuário SFTP")
    val s_sftpPassword get() = pick(lang, "SFTP password", "Contraseña SFTP", "Password SFTP", "Mot de passe SFTP", "SFTP-Passwort", "Senha SFTP")
    val s_keyPath get() = pick(lang, "SSH key path (optional)", "Ruta clave SSH (opcional)", "Percorso chiave SSH (opzionale)", "Chemin de la clé SSH (optionnel)", "SSH-Schlüsselpfad (optional)", "Caminho da chave SSH (opcional)")
    val s_sftpInitialFolder get() = pick(lang, "Initial SFTP folder", "Carpeta inicial SFTP", "Cartella iniziale SFTP", "Dossier initial SFTP", "SFTP-Startordner", "Pasta inicial SFTP")
    val s_sftpNote get() = pick(lang, "Direct SFTP (no bridge). Requires JSch in the APK.", "SFTP directo (sin puente). Requiere JSch en el APK.", "SFTP diretto (senza bridge). Richiede JSch nell'APK.", "SFTP direct (sans pont). Nécessite JSch dans l'APK.", "Direktes SFTP (ohne Bridge). Erfordert JSch in der APK.", "SFTP direto (sem ponte). Requer JSch no APK.")
    val s_saveBtn get() = pick(lang, "SAVE", "GUARDAR", "SALVA", "ENREGISTRER", "SPEICHERN", "SALVAR")
    val s_cancelBtn get() = pick(lang, "CANCEL", "CANCELAR", "ANNULLA", "ANNULER", "ABBRECHEN", "CANCELAR")
    val s_playScopeTitle get() = pick(lang, "Play what?", "¿Qué reproducir?", "Cosa riprodurre?", "Que lire ?", "Was abspielen?", "O que reproduzir?")
    val s_playOnlySong get() = pick(lang, "🎧 This song only", "🎧 Solo esta canción", "🎧 Solo questo brano", "🎧 Ce titre seulement", "🎧 Nur dieser Titel", "🎧 Só esta música")
    val s_playWholeAlbum get() = pick(lang, "💿 Whole album", "💿 Álbum completo", "💿 Album intero", "💿 Album entier", "💿 Ganzes Album", "💿 Álbum completo")
    val s_shareQr get() = pick(lang, "📷 QR", "📷 QR", "📷 QR", "📷 QR", "📷 QR", "📷 QR")
    val s_scanQr get() = pick(lang, "📷 Scan QR", "📷 Escanear QR", "📷 Scansiona QR", "📷 Scanner le QR", "📷 QR scannen", "📷 Ler QR")
    val s_pasteLink get() = pick(lang, "🔗 Paste link", "🔗 Pegar enlace", "🔗 Incolla link", "🔗 Coller le lien", "🔗 Link einfügen", "🔗 Colar link")
    val s_qrTitle get() = pick(lang, "Share source", "Compartir fuente", "Condividi sorgente", "Partager la source", "Quelle teilen", "Compartilhar fonte")
    val s_qrIncludePass get() = pick(lang, "Include password in the QR?", "¿Incluir la contraseña en el QR?", "Includere la password nel QR?", "Inclure le mot de passe dans le QR ?", "Passwort im QR einschließen?", "Incluir a senha no QR?")
    val s_qrIncludePassBody get() = pick(
        lang,
        "Without password (recommended): the other phone will create the source and ask for the password there. With password: the QR itself is the credential — anyone who sees it can connect.",
        "Sin contraseña (recomendado): el otro teléfono crea la fuente y pedirá la contraseña allí. Con contraseña: el QR es la credencial — quien lo vea puede conectarse.",
        "Senza password (consigliato): l'altro telefono crea la sorgente e chiederà la password lì. Con password: il QR è la credenziale — chi lo vede può connettersi.",
        "Sans mot de passe (recommandé) : l'autre téléphone créera la source et demandera le mot de passe là-bas. Avec mot de passe : le QR est l'identifiant — quiconque le voit peut se connecter.",
        "Ohne Passwort (empfohlen): Das andere Handy erstellt die Quelle und fragt dort nach dem Passwort. Mit Passwort: Der QR ist die Zugangsdaten — wer ihn sieht, kann sich verbinden.",
        "Sem senha (recomendado): o outro telefone cria a fonte e pedirá a senha lá. Com senha: o QR é a credencial — quem o vir pode conectar."
    )
    val s_qrWithPass get() = pick(lang, "With password", "Con contraseña", "Con password", "Avec mot de passe", "Mit Passwort", "Com senha")
    val s_qrNoPass get() = pick(lang, "Without password", "Sin contraseña", "Senza password", "Sans mot de passe", "Ohne Passwort", "Sem senha")
    val s_qrPasteTitle get() = pick(lang, "Paste share link", "Pegar enlace compartido", "Incolla link condiviso", "Coller le lien partagé", "Geteilten Link einfügen", "Colar link compartilhado")
    val s_qrPasteHint get() = pick(lang, "pixeltape://source?...", "pixeltape://source?...", "pixeltape://source?...", "pixeltape://source?...", "pixeltape://source?...", "pixeltape://source?...")
    val s_qrInvalid get() = pick(lang, "⚠ Invalid Pixel Tape link.", "⚠ Enlace de Pixel Tape no válido.", "⚠ Link Pixel Tape non valido.", "⚠ Lien Pixel Tape invalide.", "⚠ Ungültiger Pixel-Tape-Link.", "⚠ Link do Pixel Tape inválido.")
    val s_qrScanned get() = pick(lang, "Scanned. Review and save the source.", "Escaneado. Revisa y guarda la fuente.", "Scansionato. Rivedi e salva la sorgente.", "Scanné. Vérifiez et enregistrez la source.", "Gescannt. Prüfen und Quelle speichern.", "Lido. Revise e salve a fonte.")
    val s_qrNoScanner get() = pick(lang, "No QR scanner app found. Paste the link instead.", "Sin app de escaneo QR. Pega el enlace.", "Nessuna app di scansione QR. Incolla il link.", "Aucune application de scan QR. Collez le lien.", "Keine QR-Scanner-App gefunden. Link einfügen.", "Nenhum app de leitura de QR. Cole o link.")
    val s_qrScanHint get() = pick(lang, "Point at the QR code", "Apunta al código QR", "Punta al codice QR", "Visez le code QR", "Auf den QR-Code zeigen", "Aponte para o código QR")
    val s_qrScanDenied get() = pick(lang, "Camera permission denied. Paste the link instead.", "Permiso de cámara denegado. Pega el enlace.", "Permesso fotocamera negato. Incolla il link.", "Autorisation caméra refusée. Collez le lien.", "Kamera-Berechtigung verweigert. Link einfügen.", "Permissão da câmera negada. Cole o link.")
    val s_recents get() = pick(lang, "🕐 Recents", "🕐 Recientes", "🕐 Recenti", "🕐 Récents", "🕐 Zuletzt", "🕐 Recentes")
    val s_clearRecents get() = pick(lang, "Clear recents", "Borrar recientes", "Cancella recenti", "Effacer les récents", "Verlauf löschen", "Limpar recentes")
    val s_tabPodcasts get() = pick(lang, "PODCASTS", "PODCASTS", "PODCAST", "PODCASTS", "PODCASTS", "PODCASTS")
    val s_podcasts get() = pick(lang, "PODCASTS", "PODCASTS", "PODCAST", "PODCASTS", "PODCASTS", "PODCASTS")
    val s_podcastAddFeed get() = pick(lang, "＋ Add feed by URL", "＋ Añadir feed por URL", "＋ Aggiungi feed da URL", "＋ Ajouter un flux par URL", "＋ Feed per URL hinzufügen", "＋ Adicionar feed por URL")
    val s_podcastSearch get() = pick(lang, "Search podcasts…", "Buscar podcasts…", "Cerca podcast…", "Rechercher des podcasts…", "Podcasts suchen…", "Pesquisar podcasts…")
    val s_podcastSearchHint get() = pick(lang, "iTunes + gPodder directory. Tap a result to subscribe.", "Directorio iTunes + gPodder. Toca un resultado para suscribirte.", "Directory iTunes + gPodder. Tocca un risultato per iscriverti.", "Annuaire iTunes + gPodder. Touchez un résultat pour vous abonner.", "iTunes + gPodder-Verzeichnis. Tippe auf ein Ergebnis zum Abonnieren.", "Diretório iTunes + gPodder. Toque num resultado para subscrever.")
    val s_podcastNoFeeds get() = pick(lang, "No podcasts yet. Add a feed by URL or search the directory.", "Aún sin podcasts. Añade un feed por URL o busca en el directorio.", "Nessun podcast. Aggiungi un feed da URL o cerca nella directory.", "Pas encore de podcasts. Ajoutez un flux par URL ou cherchez dans l'annuaire.", "Noch keine Podcasts. Feed per URL hinzufügen oder im Verzeichnis suchen.", "Ainda sem podcasts. Adicione um feed por URL ou pesquise no diretório.")
    val s_podcastRefresh get() = pick(lang, "Refresh feeds", "Actualizar feeds", "Aggiorna feed", "Actualiser les flux", "Feeds aktualisieren", "Atualizar feeds")
    val s_podcastNew get() = pick(lang, "NEW", "NUEVO", "NUOVO", "NOUVEAU", "NEU", "NOVO")
    val s_podcastPlayed get() = pick(lang, "Played", "Escuchado", "Ascoltato", "Écouté", "Gehört", "Ouvido")
    val s_podcastDownloaded get() = pick(lang, "Downloaded", "Descargado", "Scaricato", "Téléchargé", "Heruntergeladen", "Baixado")
    val s_podcastEffects get() = pick(lang, "Channel effects", "Efectos del canal", "Effetti del canale", "Effets de la chaîne", "Kanal-Effekte", "Efeitos do canal")
    val s_podcastSpeed get() = pick(lang, "Speed", "Velocidad", "Velocità", "Vitesse", "Geschwindigkeit", "Velocidade")
    val s_podcastTrim get() = pick(lang, "Trim silences", "Recortar silencios", "Taglia silenzi", "Couper les silences", "Stille kürzen", "Cortar silêncios")
    val s_podcastTrimOff get() = pick(lang, "Off", "No", "Off", "Non", "Aus", "Não")
    val s_podcastTrimSoft get() = pick(lang, "Soft", "Suave", "Leggero", "Doux", "Leicht", "Suave")
    val s_podcastTrimMedium get() = pick(lang, "Medium", "Medio", "Medio", "Moyen", "Mittel", "Médio")
    val s_podcastTrimAggressive get() = pick(lang, "Aggressive", "Agresivo", "Aggressivo", "Agressif", "Aggressiv", "Agressivo")
    val s_podcastBoost get() = pick(lang, "Volume boost", "Subir volumen", "Volume alza", "Volume +", "Lautstärke +", "Volume +")
    val s_podcastAutoDeletePlayed get() = pick(lang, "Delete played episodes after", "Borrar episodios escuchados tras", "Elimina episodi ascoltati dopo", "Supprimer les épisodes écoutés après", "Gehörte Episoden löschen nach", "Excluir episódios ouvidos após")
    val s_podcastAutoDeleteDays get() = pick(lang, "Delete played after (days, 0=off)", "Borrar escuchados tras (días, 0=no)", "Elimina ascoltati dopo (giorni, 0=off)", "Supprimer après écoute (jours, 0=off)", "Nach Tagen löschen (0=aus)", "Excluir após (dias, 0=off)")
    val s_podcastAutoDownload get() = pick(lang, "Auto-download new episodes", "Descargar episodios nuevos", "Scarica nuovi episodi", "Télécharger les nouveaux épisodes", "Neue Episoden laden", "Baixar episódios novos")
    val s_podcastKeepMax get() = pick(lang, "Keep max episodes (0=unlimited)", "Guardar máx. episodios (0=sin límite)", "Tieni max episodi (0=illimitato)", "Garder max épisodes (0=illimité)", "Max. Episoden behalten (0=unbegrenzt)", "Manter máx. episódios (0=ilimitado)")
    val s_podcastWifiOnly get() = pick(lang, "Auto-download on Wi-Fi only", "Descarga automática solo Wi-Fi", "Download automatico solo Wi-Fi", "Téléchargement auto sur Wi-Fi seulement", "Auto-Download nur Wi-Fi", "Download automático só Wi-Fi")
    val s_podcastLimitGb get() = pick(lang, "Download limit GB (0=unlimited)", "Límite descarga GB (0=sin límite)", "Limite download GB (0=illimitato)", "Limite téléchargement Go (0=illimité)", "Download-Limit GB (0=unbegrenzt)", "Limite download GB (0=ilimitado)")
    val s_podcastSkipIntro get() = pick(lang, "Skip intro (sec)", "Saltar intro (seg)", "Salta intro (sec)", "Ignorer l'intro (sec)", "Intro überspringen (Sek.)", "Pular intro (seg)")
    val s_podcastSkipOutro get() = pick(lang, "Skip outro (sec)", "Saltar outro (seg)", "Salta outro (sec)", "Ignorer la fin (sec)", "Outro überspringen (Sek.)", "Pular outro (seg)")
    val s_podcastChapters get() = pick(lang, "Chapters", "Capítulos", "Capitoli", "Chapitres", "Kapitel", "Capítulos")
    val s_podcastDeleteFeed get() = pick(lang, "Delete podcast…", "Borrar podcast…", "Elimina podcast…", "Supprimer le podcast…", "Podcast löschen…", "Excluir podcast…")
    val s_podcastMarkPlayed get() = pick(lang, "Mark played", "Marcar escuchado", "Segna ascoltato", "Marquer écouté", "Als gehört markieren", "Marcar como ouvido")
    val s_podcastUnsubscribe get() = pick(lang, "Unsubscribe", "Cancelar suscripción", "Annulla iscrizione", "Se désabonner", "Abbestellen", "Cancelar subscrição")
    val s_podcastFeedUrl get() = pick(lang, "Feed URL", "URL del feed", "URL del feed", "URL du flux", "Feed-URL", "URL do feed")
    val s_podcastEpisodeCount get() = pick(lang, "episodes", "episodios", "episodi", "épisodes", "Episoden", "episódios")
    val s_podcastSubscribe get() = pick(lang, "Subscribe", "Suscribirse", "Iscriviti", "S'abonner", "Abonnieren", "Subscrever")
    val s_podcastSubscribed get() = pick(lang, "Subscribed", "Suscrito", "Iscritto", "Abonné", "Abonniert", "Subscrito")
    val s_podcastAddedFeed get() = pick(lang, "Podcast added.", "Podcast añadido.", "Podcast aggiunto.", "Podcast ajouté.", "Podcast hinzugefügt.", "Podcast adicionado.")
    val s_podcastFeedError get() = pick(lang, "⚠ Could not load feed.", "⚠ No se pudo cargar el feed.", "⚠ Impossibile caricare il feed.", "⚠ Impossible de charger le flux.", "⚠ Feed konnte nicht geladen werden.", "⚠ Não foi possível carregar o feed.")
    val s_podcastNoAudio get() = pick(lang, "⚠ Episode has no audio enclosure.", "⚠ El episodio no tiene audio.", "⚠ Episodio senza audio.", "⚠ Épisode sans audio.", "⚠ Episode ohne Audio.", "⚠ Episódio sem áudio.")
    val s_podcastNowPlayingFeed get() = pick(lang, "Podcast effects", "Efectos del podcast", "Effetti podcast", "Effets du podcast", "Podcast-Effekte", "Efeitos do podcast")
    fun s_playbackError(detail: String): String =
        pick(lang, "⚠ Playback error: $detail. Tap play to retry or skip to next.", "⚠ Error de reproducción: $detail. Toca play para reintentar o salta al siguiente.", "⚠ Errore di riproduzione: $detail. Tocca play per riprovare o salta al successivo.", "⚠ Erreur de lecture : $detail. Touchez lecture pour réessayer ou passez au suivant.", "⚠ Wiedergabefehler: $detail. Tippe auf Play zum Wiederholen oder springe weiter.", "⚠ Erro de reprodução: $detail. Toque em reproduzir para tentar novamente ou salte para o próximo.")
    val s_podcastBackChannels get() = pick(lang, "← Podcasts", "← Podcasts", "← Podcast", "← Podcasts", "← Podcasts", "← Podcasts")
    val s_podcastTapChannel get() = pick(lang, "Tap a channel to open its episodes.", "Toca un canal para abrir sus episodios.", "Tocca un canale per aprire gli episodi.", "Touchez une chaîne pour ouvrir ses épisodes.", "Tippe auf einen Kanal für seine Episoden.", "Toque num canal para abrir os episódios.")
    val s_podcastUnlimited get() = pick(lang, "Unlimited", "Sin límite", "Illimitato", "Illimité", "Unbegrenzt", "Ilimitado")
    val s_podcastDeleteKeepFiles get() = pick(lang, "Delete subscription only (keep downloaded files)", "Borrar solo la suscripción (conservar descargados)", "Elimina solo l'iscrizione (mantiene scaricati)", "Supprimer l'abonnement seulement (fichiers conservés)", "Nur Abo löschen (Dateien behalten)", "Excluir só a subscrição (manter baixados)")
    val s_podcastDeleteWithFiles get() = pick(lang, "Delete subscription and downloaded files", "Borrar suscripción y ficheros descargados", "Elimina iscrizione e file scaricati", "Supprimer l'abonnement et les fichiers téléchargés", "Abo und heruntergeladene Dateien löschen", "Excluir subscrição e ficheiros baixados")
    val s_podcastOpenEffects get() = pick(lang, "🎧 Channel effects", "🎧 Efectos del canal", "🎧 Effetti del canale", "🎧 Effets de la chaîne", "🎧 Kanal-Effekte", "🎧 Efeitos do canal")
    val s_podcastMarkAllPlayed get() = pick(lang, "Mark all episodes as played", "Marcar todos como escuchados", "Segna tutti come ascoltati", "Marquer tous comme écoutés", "Alle als gehört markieren", "Marcar todos como ouvidos")
    val s_podcastMarkAllUnplayed get() = pick(lang, "Mark all episodes as unplayed", "Marcar todos como no escuchados", "Segna tutti come non ascoltati", "Marquer tous comme non écoutés", "Alle als ungehört markieren", "Marcar todos como não ouvidos")
    val s_podcastDeleteAllDownloads get() = pick(lang, "Delete all downloads of this channel", "Borrar todas las descargas del canal", "Elimina tous les scaricati del canale", "Supprimer tous les téléchargements de la chaîne", "Alle Downloads dieses Kanals löschen", "Excluir todos os downloads do canal")
    val s_podcastMarkAllNew get() = pick(lang, "Mark latest 3 as new", "Marcar los 3 últimos como nuevos", "Segna gli ultimi 3 come nuovi", "Marquer les 3 derniers comme nouveaux", "Letzte 3 als neu markieren", "Marcar os 3 últimos como novos")
    val s_podcastApplyPlayedDelete get() = pick(lang, "Apply played-auto-delete now", "Aplicar borrado de escuchados ya", "Applica eliminazione ascoltati ora", "Appliquer la suppression des écoutés maintenant", "Gehört-Löschen jetzt anwenden", "Aplicar exclusão de ouvidos agora")
    val s_podcastMyChannels get() = pick(lang, "MY CHANNELS", "MIS CANALES", "I MIEI CANALI", "MES CHAÎNES", "MEINE KANÄLE", "MEUS CANAIS")
    val s_podcastNewUnplayed get() = pick(lang, "NEW & UNPLAYED", "NUEVOS SIN ESCUCHAR", "NUOVI NON ASCOLTATI", "NOUVEAUX NON ÉCOUTÉS", "NEU & UNGEHÖRT", "NOVOS NÃO OUVIDOS")
    val s_podcastOnlineOnly get() = pick(lang, "Online only", "Solo online", "Solo online", "En ligne seulement", "Nur online", "Só online")
    val s_podcastSearchResults get() = pick(lang, "SEARCH RESULTS", "RESULTADOS DE BÚSQUEDA", "RISULTATI DI RICERCA", "RÉSULTATS DE RECHERCHE", "SUCHERGEBNISSE", "RESULTADOS DA PESQUISA")
    val s_podcastCloseSearch get() = pick(lang, "✕ Close search", "✕ Cerrar búsqueda", "✕ Chiudi ricerca", "✕ Fermer la recherche", "✕ Suche schließen", "✕ Fechar pesquisa")
    val s_podcastBackToChannels get() = pick(lang, "← My channels", "← Mis canales", "← I miei canali", "← Mes chaînes", "← Meine Kanäle", "← Meus canais")
    val s_language get() = pick(lang, "LANGUAGE", "IDIOMA", "LINGUA", "LANGUE", "SPRACHE", "IDIOMA")

    val s_certTitle get() = pick(lang, "🔒 Unverified certificate", "🔒 Certificado no verificado", "🔒 Certificato non verificato", "🔒 Certificat non vérifié", "🔒 Nicht verifiziertes Zertifikat", "🔒 Certificado não verificado")
    val s_trust get() = pick(lang, "TRUST", "CONFIAR", "CONFIDA", "FAIRE CONFIANCE", "VERTRAUEN", "CONFIRMAR")
    val s_certBody get() = pick(lang,
        "Trust THIS certificate for this server? The fingerprint will be saved and you won't be asked again (if it changes, you'll be notified).",
        "¿Confiar en ESTE certificado para este servidor? Se guardará la huella y no volverá a preguntar (si cambia, te avisaré).",
        "Fidarsi di QUESTO certificato per questo server? L'impronta verrà salvata e non verrà più chiesto (se cambia, sarai avvisato).",
        "Faire confiance à CE certificat pour ce serveur ? L'empreinte sera enregistrée et vous ne serez plus interrogé (en cas de changement, vous serez averti).",
        "Diesem Zertifikat für diesen Server vertrauen? Der Fingerabdruck wird gespeichert und Sie werden nicht mehr gefragt (bei Änderungen werden Sie benachrichtigt).",
        "Confiar NESTE certificado para este servidor? A impressão digital será salva e você não será perguntado novamente (se mudar, você será avisado)."
    )
    val s_host get() = pick(lang, "Host", "Host", "Host", "Hôte", "Host", "Host")
    val s_subject get() = pick(lang, "Subject", "Titular", "Soggetto", "Titulaire", "Inhaber", "Titular")
    val s_issuer get() = pick(lang, "Issuer", "Emisor", "Emittente", "Émetteur", "Aussteller", "Emissor")
    val s_expires get() = pick(lang, "Expires", "Caduca", "Scade", "Expire le", "Gültig bis", "Validade")

    fun fmtSongs(count: Int, sizeText: String): String = "$count $s_songs · $sizeText"
    fun fmtResults(count: Int): String = "$count $s_results"
}

fun langLocale(lang: AppLang): java.util.Locale = when (lang) {
    AppLang.EN -> java.util.Locale.ENGLISH
    AppLang.ES -> java.util.Locale("es", "ES")
    AppLang.IT -> java.util.Locale.ITALIAN
    AppLang.FR -> java.util.Locale.FRENCH
    AppLang.DE -> java.util.Locale.GERMAN
    AppLang.PT -> java.util.Locale("pt", "PT")
}
