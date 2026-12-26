# UTubeSummary user guide

UTubeSummary summarizes YouTube and BiliBili videos, web articles, documents, images and plain text with an
AI model **you** choose, using **your own** API key ("bring your own key"). This guide walks through every
screen and every setting, step by step. For what is stored and sent where, see the
[privacy policy](../PRIVACY.md).

**How to read this guide.** Menu paths are written with arrows: *Settings → AI Provider* means "open **Settings**
(the gear icon at the top left of Home), then tap **AI Provider**". Names of buttons and labels appear in **bold**
exactly as the app shows them in English. Pictures are in [`docs/images`](images); each step says what you should
see afterwards.

## Contents

1. [Install and first start](#1-install-and-first-start)
2. [Set up an AI provider](#2-set-up-an-ai-provider)
3. [The Home screen](#3-the-home-screen)
4. [Summarize something](#4-summarize-something)
5. [Profiles, language and length](#5-profiles-language-and-length)
6. [Work with the result](#6-work-with-the-result)
7. [Share sheet, text selection and the instant dialog](#7-share-sheet-text-selection-and-the-instant-dialog)
8. [History](#8-history)
9. [Tablets and landscape](#9-tablets-and-landscape)
10. [Every setting, one by one](#10-every-setting-one-by-one)
11. [Privacy and your data](#11-privacy-and-your-data)
12. [Troubleshooting](#12-troubleshooting)
13. [Quick reference](#13-quick-reference)

---

## 1. Install and first start

### 1.1 Choose a build

| Build | Good for | Notes |
|---|---|---|
| **gms** | Most phones | Smaller. Reads text from images with Google Play Services. |
| **standalone** | Phones without Google Play Services | Bigger. The text recognition model is inside the app and works offline. |

Both need **Android 13 or newer**. A new version installs over the old one if it is the same build type; your
provider, key, profiles and History are kept.

### 1.2 First start: the tutorial

The first time you open the app, a five-page tutorial explains the main ideas. Use **Next** to move on, **Previous**
to go back (on the first page the left button is **Skip**), or tap a dot of the page indicator to jump.

<img src="images/01-onboarding-welcome.png" width="260" alt="Tutorial page 1: Welcome to UTubeSummary">

| Page | What it tells you |
|---|---|
| **Welcome to UTubeSummary!** | The app summarizes websites, articles and YouTube videos. |
| **AI Providers & Quick Switcher** | You bring your own API key. Tap the switcher to select providers and models, or long-press and drag (↔ provider, ↕ model) to switch instantly. |
| **Paste & Summarize** | Paste a link, choose a profile and the language below the input, then ask follow-up questions. |
| **Instant Share Overlay** | Share a link to the app to get a summary in an overlay. |
| **History & Offline Search** | Your past summaries are kept in History. |

<img src="images/02-onboarding-providers.png" width="260" alt="Tutorial page 2: AI Providers and Quick Switcher with the demo switcher">

On the **last** page two buttons appear: **Setup AI** (opens the provider setup right away, see
[section 2](#2-set-up-an-ai-provider)) and **Finish**.

You can watch the tutorial again at any time: *Settings → Tutorial*.

---

## 2. Set up an AI provider

The app cannot summarize anything until one provider is configured. You need an account with the provider and an
**API key** (a long secret text). The key is stored **encrypted on your device** and is only sent to the provider
you chose.

### 2.1 Which providers are available

| Provider | Needs | Notes |
|---|---|---|
| OpenAI, Gemini, Claude, DeepSeek, Mistral, OpenRouter, Qwen, Kimi, MiniMax, Zhipu, NVIDIA | An API key | The official address is filled in for you. |
| Ollama | A server address | A key is not asked for. Enter the address of your own server, for example `192.168.1.10:11434`. |
| LM Studio | A server address | A key (token) is optional. Example address: `http://192.168.1.10:1234/v1`. |
| Custom Provider | A server address | Any OpenAI-compatible server. A key is optional. Example: `https://example.com/v1`. |

Local servers (Ollama, LM Studio) must be reachable from the phone, usually the same Wi-Fi network.

### 2.2 Add a provider with an API key (OpenAI, Gemini, Claude and so on)

1. On Home tap the **gear icon** (top left) to open **Settings**.
2. In the group with the AI items tap **AI Provider**. The dialog **AI Provider** opens with a list of providers.

   <img src="images/03-provider-dialog-key.png" width="260" alt="The AI Provider dialog with the provider list, the address field and the API key field">

3. Tap the provider you want. It gets a highlighted frame.
4. The field **Custom URL** shows the provider's official address as a faint hint. Leave it empty unless you use a
   proxy or a regional endpoint.
5. In the field **\* Set API Key** paste your key. Tap the clipboard icon at the end of the field to paste, and the
   same icon clears it. The key is hidden as dots. A star means the field is required.
6. Tap **Test**. The app asks the server whether the address and the key work and shows one of:
   - **Connection successful. The API key was accepted.** and the number of models found (for example
     **16 models loaded.**). The model list of the provider is updated.
   - **Authentication failed (HTTP 401). Check the API key.**
   - **Endpoint not found (HTTP 404). Check the URL.**
   - **Couldn't reach the server. Check the URL and your network connection.**

   <img src="images/04-provider-dialog-test-success.png" width="260" alt="Provider dialog after a successful test showing the connection successful message">

7. Tap **Next** (you changed the provider) to go on and choose a model (see [2.4](#24-choose-and-manage-models)), or
   **OK** if you only changed the key of the provider that is already active.

If the app says the saved key **can't be read anymore** (this can happen after a phone restore), enter the key again.

### 2.3 Add a local or custom provider (Ollama, LM Studio, Custom Provider)

1. *Settings → AI Provider*, tap **Ollama**, **LM Studio** or **Custom Provider**.
2. Fill in **\* Base Url** with the address of your server. The star means it is required. The grey hint shows an
   example.
3. For LM Studio and the Custom Provider the key field is labelled **Set API Key (optional)**: fill it in only if
   your server asks for a token.
4. Tap **Test**, then **Next**.

<img src="images/05-provider-dialog-local.png" width="260" alt="The AI Provider dialog with Ollama selected and the required Base Url field">

> If **Test** says the server cannot be reached, check that the server is running, that the phone and the computer
> are on the same network and that the address includes the port.

### 2.4 Choose and manage models

After **Next**, or any time via *Settings → Select Model*, the dialog **Manage Models (provider name)** opens.

<img src="images/06-model-dialog.png" width="260" alt="Manage Models dialog with a list of models, the selected one highlighted">

- **Select a model:** tap a row. The selected row is highlighted. Tap **OK** to confirm (disabled while no model
  is selected).
- **Search a model:** type part of a name into **Search model**. The list shows only the models that contain it
  (capitals do not matter); the cross clears the search. The keyboard's Done key selects the model when only one
  matches. While a search is active the drag handles are hidden.
- **Use a name that is not in the list:** when what you typed is not one of the models, a row **Use "name"**
  appears above the list. Tap it to add the name at the top of the list and select it. Use this for a model your
  provider has not listed yet, or for a server that has no list.
- **Rename a model:** tap the pencil on its row, edit, and confirm with **Save edit** (or **Cancel edit**).
- **Delete a model:** tap the bin on its row.
- **Reorder:** drag a row by its handle (**Drag to reorder**).
- **Reset:** puts the list back to how it was when you opened the dialog (only active after a change).
- **Cancel** closes without saving.

If you see **No models configured. Please configure in Settings.** tap **Test** in *AI Provider* to load the list, or type the model name in **Search model** and tap **Use "name"**.

### 2.5 Switch quickly between providers and models

The badge at the top left of Home, next to the gear, shows the **provider icon and model name** in use.

<img src="images/07-home-provider-sheet.png" width="260" alt="Bottom sheet Select AI Provider with provider chips and a model list">

- **Tap the badge:** a bottom sheet **Select AI Provider** opens with the providers you set up and, below, the
  models of the active provider (**Select Model**). Tap to choose. Providers without a key show a message
  **Please configure … in Settings before use**. The button **Setup AI** opens Settings.
- **Long-press the badge and drag, then release:** the **Quick Switch** popup appears. Drag **left or right**
  (↔ **Provider**) to change the provider and **up or down** (↕ **Model**) to change the model. Release to
  switch (**Release to switch**).

<img src="images/08-quick-switch.png" width="260" alt="Quick Switch popup while dragging, showing provider and model">

### 2.6 Change the order of providers

In the **AI Provider** dialog drag a provider by its handle to put the ones you use most at the top. Tap **OK**
to save. This order is used by the bottom sheet and by Quick Switch.

---

## 3. The Home screen

Home is where you summarize.

<img src="images/09-home-empty.png" width="260" alt="Home screen with the title bar, the input field and the floating buttons">

| Area | What it does |
|---|---|
| **Gear icon** (top left) | Opens **Settings**. |
| **Provider and model badge** (next to the gear) | Tap to choose provider and model; long-press and drag for Quick Switch. |
| **Clock icon** (top right) | Opens **History**. |
| **Input field** (**URL / Text**) | Where you paste a link, type text or see the name of a chosen file. |
| **Profile chip** | The style of the summary (only shown when you have more than one profile). |
| **Language chip** | The language of the summary. |
| **Short / Middle / Long** | The length of the summary. |
| **Large round button** (bottom right) | Paste (empty input), **Summarize** (input present) or **Regenerate** (result is up to date). |
| **+ button** (above the large button) | **Image**, **Camera**, **Document**. |

### 3.1 The input field

- A small **badge** at the start shows what the app recognized: YouTube, BiliBili, web article, document, or text.
- The **x** at the end (**Clear**) empties the field.
- For long text (at least 100 characters or more than one line) an arrow (**Expand** / **Collapse**) opens the field
  up to seven lines.
- For plain text, a hint **Approximate tokens: n** shows roughly how much the model will read (about 100 tokens per
  75 words). It is not shown for links and files.
- The keyboard's **Done** key starts the summary, like the round button.

<img src="images/10-home-input-link.png" width="260" alt="Input field with a YouTube link and its badge, and the profile, language and length controls below">

### 3.2 The large round button

| Icon | Meaning |
|---|---|
| Clipboard | The field is empty: tap to paste from the clipboard (**Paste from clipboard**). |
| Check mark | There is input: tap to summarize (**Summarize**). |
| Circular arrow | You already have a result for this input and these settings: tap to make a new one (**Regenerate**). |
| Spinner | The app is working. Tapping shows **The document is still being processed…**. |

### 3.3 The + button (files, images, camera)

Tap **+**. Three entries appear: **Image**, **Camera**, **Document**. Tap **+** again (it turns into **x**) or press the
back button to close the menu.

<img src="images/11-home-attachments-menu.png" width="260" alt="The plus button opened with the Image, Camera and Document entries">

---

## 4. Summarize something

### 4.1 Steps for every kind of content

1. Put the content into the input field (see 4.2 to 4.7).
2. Choose **profile**, **language** and **length** (see [section 5](#5-profiles-language-and-length)). The defaults
   are fine for a first try.
3. Tap the **round button** (check mark).
4. Watch the progress. The line under the bar names the step and counts the seconds (0.13.1): **Getting the
   transcript…** (video), **Reading the web page…**, **Reading the document…**, **Preparing the text…**, then **Sent 9,307
   characters to <model>, waiting for the answer…**. After 45 s a hint says that a busy or free model can take over 100 s;
   the app waits up to 10 minutes for the answer. If the model's answer could not be used the line says **The answer was not
   usable, asking again…**, and if the connection is dropped **Connection lost after N s, trying again…** (see Troubleshooting).

   <img src="images/12-home-progress.png" width="260" alt="Home while working: the message Summarizing and a Cancel button">

   Tap **Cancel** to stop. A cancelled run is not an error and nothing is saved.
5. The result card appears below the controls (see [section 6](#6-work-with-the-result)) and a copy is added to
   [History](#8-history).

Changing the profile, language or length after a result marks the result as out of date; the round button then
offers to summarize again. Switching **Short / Middle / Long** shows a summary you already made for that length
instead of calling the model again.

### 4.2 A YouTube video

1. Copy the link in the YouTube app (**Share → Copy link**) or from the browser.
2. In UTubeSummary tap the round button while the field is empty (it pastes) or paste into the field.
3. Check that the badge shows YouTube, then tap the check button.

The app reads the **subtitles** of the video. Manual subtitles are preferred over automatic ones. If you chose a
specific summary language and the video offers subtitles in that language, those are used.

> Videos without subtitles, private, removed, region-locked and age-restricted videos cannot be summarized
> (see [troubleshooting](#12-troubleshooting)).

**Title and thumbnail.** As soon as the field holds a YouTube link, a small card appears under it with the video's
thumbnail, title and channel, so you can check that it is the right video before you tap the check button. The same
card is shown above the summary and at the top of an entry in History; a tap on it opens the video in YouTube. It
follows the **Video thumbnails** switch (Settings → Display): off means no card and no request at all. The title comes
from YouTube's public title service (one small request per link, sent while you type or paste, even if you do not
summarize). If it cannot be loaded the card shows the thumbnail with "YouTube video".

### 4.3 A BiliBili video

Paste the BiliBili link and tap summarize, as for YouTube. Some videos need you to be logged in; then the app
opens the login for you. You can also do it beforehand:

1. *Settings → BiliBili Account* opens the sheet **BiliBili Login**.

   <img src="images/13-bilibili-login.png" width="260" alt="The BiliBili Login sheet showing the BiliBili sign-in page">

2. Sign in on the page as you would on the BiliBili website, then close the sheet (**Close**). Back in Settings the
   item shows your login state.
3. To log out, **long-press** *BiliBili Account* (it only reacts to long-press while you are logged in) and confirm
   **Clear BiliBili Login**.

### 4.4 A web article

Paste the link and summarize. The app downloads the page and reads its main text. If a site
blocks the app, the text is fetched through the public reader service `r.jina.ai` instead (see
[privacy](#11-privacy-and-your-data)). Pages behind a paywall or login cannot be read: **Paywall detected,
summarizing not possible.**

If you paste text that **contains** a link ("Look at this: https://…"), the setting
[*Auto Extract Web Link*](#10-every-setting-one-by-one) decides whether the link is picked out and summarized.

### 4.5 A document (PDF, Word, text, Markdown)

1. Tap **+**, then **Document**.
2. Choose a file: `.pdf`, `.docx`, `.txt` or `.md`.
3. The file name appears in the input field (read-only). Tap the check button.

Tables and line breaks of Word files are kept. Text files with a byte-order mark, UTF-16 or Windows line endings
are read correctly. If the file cannot be opened later, pick it again: **The file could not be opened. Pick it
again, or check that it is a valid file.**

### 4.6 An image or a photo

1. Tap **+**, then **Image** (choose a picture) or **Camera** (take one).
2. The text in the picture is recognized on your phone (Latin text) and then summarized.

### 4.7 Plain text

Type or paste the text into the input field and summarize. Very short text gives **Provided medium is too short.**

### 4.8 The clipboard shortcut

Long-press the app icon on your launcher and tap **Summarize from clipboard** (short name **Clipboard**). The app
opens with the clipboard content in the input field. **Nothing is sent until you tap the check button.**

### 4.8a Leaving the app while it works

A summary or a question keeps running when you press Home, switch to another app or turn the screen off. While it
works the app shows an **ongoing notification** ("Summarizing…", with the video title when it is known and a
**Cancel** button); Android needs it to keep the connection alive. When the request ends while the app is not in
front, a notification says **Summary ready** (tap it to open the result) or **Request failed** (tap it to see why).
Nothing is shown when the app is in front. Closing the instant dialog does not stop the request either; the result is
saved in History as always.

The first time you tap Summarize after updating, Android asks for the **notification permission**. If you refuse, the
request still runs in the background; you just get no notifications. Turn the notifications off or on in
*Settings → Display → Background notifications* (turning it on asks for the permission again if needed).

### 4.9 When something goes wrong

Errors appear in red under the input field. Tap **Show details** to see the provider, model and the cause (without
your key); **Hide details** closes it.

<img src="images/14-home-error-details.png" width="260" alt="An error message under the input field with Show details expanded">

The full list of messages and what to do is in [section 12](#12-troubleshooting).

---

## 5. Profiles, language and length

### 5.1 Choose a profile

A **profile** is a base prompt: it decides the style of the answer.

1. Tap the **Profile** chip (it reads **Profile: Default** and so on).
2. Pick one from the menu.

<img src="images/15-home-selectors.png" width="260" alt="The profile menu open with the six built-in profiles">

| Built-in profile | Use it for |
|---|---|
| **Default** | An overview, key points, tags and a body text. |
| **Technical Deep Dive** | Technical talks and tutorials. |
| **Critical Analysis** | A critical reading of arguments and claims. |
| **Learning Mode** | Explanations for studying. |
| **Technical Content Quality Evaluator** | Judging the quality of technical content. |
| **Quick Brief** | A very short answer. |

Except for **Default**, the answer follows the format given by the profile's prompt and is shown as formatted text.

### 5.2 Choose the language of the summary

1. Tap the **Language** chip.
2. Pick **Video language** (the language of the content), **App language**, or one of: English, French, German,
   Spanish, Italian, Portuguese, Dutch, Greek, Russian, Ukrainian, Polish, Turkish, Arabic, Hindi, Chinese,
   Japanese, Korean, Czech, Swedish.

<img src="images/16-home-language-menu.png" width="260" alt="The language menu with Video language, App language and the list of languages">

For a video, choosing a specific language also picks the subtitles in that language when the video has them. If a
summary comes out in an unexpected language, choose the language explicitly.

### 5.3 Choose the length

If the **Short / Middle / Long** buttons are shown, tap one. If you do not see them, the length options are
switched off (*Settings → Advanced Summary Setup → Use Length Options*) or the selected profile has no place for a
length: only a profile whose text contains `[Length instructions]` has the buttons. The Default profile and
**Quick Brief** have it; the other presets define their own length.

### 5.4 Edit, create and share profiles

1. *Settings → Advanced Summary Setup*, then tap **Summarization profiles**.
2. The screen **Summarization profiles** lists all profiles with a radio button. Tapping a row **selects** it as
   the profile in use. A profile you changed shows **Edited**.

   <img src="images/17-profiles-list.png" width="260" alt="Summarization profiles list with radio buttons and edit pencils">

3. **Edit:** tap the pencil. The **Default** profile says "The Default profile is edited in Advanced Summary
   Setup" and is not edited here.
4. **Create:** tap the **+** button (**New profile**).
5. In the editor fill in **Name** and **Base prompt**. Where the rules for language, length and your additional
   instructions should go, write the placeholders described in step 6.
6. Three placeholders can stand in the prompt: `[Language instructions]` (the language rule; added at the end if you
   leave it out), `[Length instructions]` (the length buttons: only a prompt that has it offers them) and
   `[Additional instructions]` (your text from *Advanced Summary Setup → Append Custom Prompt*: only a prompt that
   has it receives that text; the presets have it at their end). Only the **Default** profile returns the card with
   overview, key points and tags; every other profile returns the free-form answer its prompt describes.
7. Tap **Save**.

   <img src="images/18-profile-editor.png" width="260" alt="The profile editor with Name, Base prompt and the structured-output switch">

8. **Share** sends the profile as text. Someone else copies that text and taps the clipboard icon at the top
   right of **Summarization profiles** (**Import profile from clipboard**); the app then says **Profile imported:
   name**, or **The clipboard does not contain a shared profile.**
9. **Delete** removes your own profile; for a built-in profile the button is **Reset to preset** and restores the
   original prompt.

### 5.5 Advanced Summary Setup

*Settings → Advanced Summary Setup* (**Configure base prompt and language constraints**):

<img src="images/19-advanced-setup.png" width="260" alt="Advanced Summary Setup screen with the base prompt, the append switch and the language item">

1. **Base Prompt** shows the prompt of the **Default** profile.
2. **Append Custom Prompt** (on by default) keeps the app's prompt as it is and **adds** your own text in the field
   **Additional Prompt** ("Enter additional instructions…") to the Default profile and to every profile whose text has
   `[Additional instructions]` (the presets do; a profile without it shows a hint here). Switch it **off** to write your own
   base prompt: the field becomes editable, with the buttons **Clear** and **Reset to Default**.
3. **Dynamic Constraints (Read-only)** lists the language and length rules the app adds itself.
4. **Language** chooses the default summary language (same list as on Home).
5. **Use Length Options** switches the **Short / Middle / Long** buttons on Home on or off.
6. **Final Prompt Preview** shows the complete prompt that would be sent for the selected profile, so you can check
   your changes.

<img src="images/20-advanced-final-prompt.png" width="260" alt="The Final Prompt Preview card at the bottom of Advanced Summary Setup">

---

## 6. Work with the result

<img src="images/21-home-result-card.png" width="260" alt="A summary card with title, author, tags, overview, key points and text">

The **result card** shows (depending on the profile): the **title** and **author** (shown only when known), the
**tags**, the **Overview**, the **key points** and the summary text. Long text can be unfolded with **Show More** and
folded with **Show Less**. The small badge shows the kind of source (YouTube, BiliBili, article, document, text).

### 6.1 The action buttons

<img src="images/22-home-result-actions.png" width="260" alt="The row of action buttons under a summary: read aloud, link, copy, share, save">

| Button | What it does |
|---|---|
| Speaker (**Read**) | Reads the summary aloud with the phone's text-to-speech. Tap again to stop (**Stop**). While reading, **Pause** / **Continue** and the speed button appear; tap the speed button to cycle through the speeds. |
| Link (**Original link**) | Opens the video or article. |
| Copy (**Copy**) | Copies the summary as plain text (**Copied**). |
| Share (**Share**) | Shares the summary as Markdown: title, link, key points, text, tags. |
| Save (**Save as Markdown file**) | Saves a `.md` file where you choose (**Saved**). |

If the speech engine is missing or does not know the language you may see **Text-to-speech engine failed to
initialize.** or **Text-to-speech language not supported.** Install or update a speech engine in the Android
settings.

### 6.1a The transcript

Below the summary card the chip **Transcript** opens a menu: **Copy transcript**, **Share transcript** and **Save
transcript as Markdown**. It gives the text the summary was made from (the video's subtitles, the article or the
document text) with the title, channel, link and language at the top. On Home it is there as long as the text is in
memory (as long as you can ask questions). In History the chip is on every entry; for an entry without a saved text the
app **fetches the text again** (a video's subtitles, a web page), which needs the network; a document is offered only
when its text was saved. A transcript of more than 100,000 characters is shared as a file instead of text, and one of
more than 500,000 characters cannot be copied (save it instead).

### 6.2 Ask about this content

Right after a summary, the box **Ask about this content** appears under the card.

<img src="images/23-home-question-box.png" width="260" alt="Ask about this content box with a question field and an answer">

1. Type your question in **Ask a question…**.
2. Tap **Send question**.
3. The answer appears above the field; **Copy answer** copies it.

4. After the first answer, three buttons appear below the conversation: **copy**, **share** and **save**. They
   export the **summary together with all questions and answers** of this video as one Markdown text (a file called
   `<title> - questions.md` when you save). The buttons of the summary card itself still handle the summary alone.

The text of the video, article or document is sent with your question to your provider. Earlier questions and
answers count as context (the last 10). **Every answered question is kept** with the History entry of that video,
page or text (0.12.0): summarize the same link again, or open the entry in History, and the conversation is there and
continues. A question that failed or was cancelled is not kept. Under each answer are its date and the model that
answered, **Copy answer** and **Delete question** (the message **Question deleted** has **Undo**). You can also ask
about entries that are already in History, see [8.10](#810-ask-about-an-entry-in-history).

---

## 7. Share sheet, text selection and the instant dialog

You do not have to open the app first.

### 7.1 Share a link or a file

1. In YouTube, a browser or any other app, tap **Share**.
2. In the share sheet choose one of the two targets of the app:
   - **UTubeSummary** opens the app's Home screen with the link in the input field, so you can pick the profile and
     the language before you summarize.
   - **Instant Summarize** shows a floating dialog on top of the current app (see 7.3).

   <img src="images/24-share-sheet.png" width="260" alt="Android share sheet with the UTubeSummary and Instant Summarize targets">

Documents (PDF, Word, ...) and images can be shared the same way.

**A shared link always lands on Home.** Even if History or Settings is open when you share, the app comes back to
the Home screen with the link in the input field.

### 7.2 Summarize selected text

1. Select text in any app.
2. In the selection menu tap **Instant Summarize** (on some phones it is under **⋮ More**).

<img src="images/25-text-selection-menu.png" width="260" alt="Text selection menu with the Summarize entry">

### 7.3 The instant dialog

<img src="images/26-instant-dialog.png" width="260" alt="The instant dialog with profile and language chips and a finished summary">

- The dialog shows the title, the **Profile** and **Language** chips, and the progress.
- Changing profile or language summarizes the same text again.
- After the summary you can copy it (**Copied**) or share it (**Share**).
- **Open in App** continues on the Home screen with the same input. The close icon closes the dialog.
- If something fails, an error with **Open in App** appears.

---

## 8. History

Every summary is saved on your device. Open History with the **clock icon** at the top right of Home.

<img src="images/27-history-list.png" width="260" alt="History list with entries grouped by date, thumbnails and badges">

### 8.1 Find an entry

- **Search** by title, author or text with the search bar; it also finds words in the **questions and answers** kept
  for an entry. A row shows **n questions** when the entry has any.
- **Filter chips:** **Pinned** (only pinned entries), **Profile** (all or one profile) and the content types
  **Video**, **Article**, **Document**, **Text**.
- **Sort chip:** **Newest first**, **Oldest first** or **Title A-Z**. Pinned entries always stay on top.

<img src="images/28-history-filters.png" width="260" alt="The History filter chips and an active search">

If nothing matches you see **Nothing found**; with an empty History you see **You haven't summarized anything yet.**

### 8.2 Open an entry

Tap a row. A sheet opens with the summary and its actions (on a tablet the entry opens on the right). The sheet
has **Pin** / **Unpin**, **Summarize again with other settings**, **Update** (videos and web pages) and the card
with the summary.

<img src="images/29-history-detail.png" width="260" alt="History entry sheet with the summary of a video">

### 8.3 One entry, one summary

An entry is **one video, page or text** and keeps its **newest summary only**. Summarizing the same item again
(with another profile, language or length, or with the link written in another form) **replaces** the earlier
summary in the same entry; there is no list of older summaries. The header line of the card shows the profile,
language, length and date of the summary you see. To get rid of it, delete the entry.

What makes two entries the same one:

- **YouTube:** the video id. `youtube.com/watch?v=ID`, `youtu.be/ID`, Shorts, embed and links with `si=`, `is=`,
  `t=` or other parameters are the same video.
- **Other web pages:** the link without `www.`/`m.`, without `http`/`https` difference, fragment, trailing `/` and
  tracking parameters (`utm_…`, `fbclid`, `gclid`…).
- **Pasted text:** the text itself. **Documents and images:** the exact link of the file on this device.

Older versions kept one summary per profile, language and length. The first start of this version cuts every
entry to its newest summary and joins entries of the same video; the older summaries are gone from the History
(a snapshot from before still has them, see 8.9). Take **Export history** first if you want to keep a copy.

### 8.4 Pin, delete and select several

- **Pin:** open the entry and tap **Pin**. A pin shows on the row.
- **Delete one:** swipe the row **to the left**. The message **Summary deleted** has **Undo**.
- **Select several:** **long-press** a row. A check mark appears; tap more rows. The top bar shows **n selected**
  with **Pin** and **Delete** icons and a close icon to leave the selection.

<img src="images/30-history-selection.png" width="260" alt="History in selection mode with three entries checked and the count in the top bar">

### 8.5 Summarize again with other settings

Open an entry and tap **Summarize again with other settings**. Home opens with the original source in the input
field so you can change profile, language, length or model.

### 8.6 Update an entry

*Update* is for **videos and web pages** (text and documents have no button). It fetches the source **again** and
makes the summary of the entry again from the new content with the profile, language and length it had and
with your **current provider and model**.

1. Open the entry and tap **Update**.
2. The dialog **Update this entry?** says how many summaries will be made again. Every summary is one model call,
   so check this number. Tap **Update** to continue or **Cancel**.

   <img src="images/31-history-update-confirm.png" width="260" alt="The Update this entry dialog with the number of summaries">

3. The app shows **Fetching the source…**, then **Updating 1/3…** and so on. **Cancel** stops it
   (**Update cancelled**).

   <img src="images/32-history-update-progress.png" width="260" alt="Update in progress with the counter and a Cancel button">

4. When it is done you see one of:
   - **Updated n summaries** — the new summaries replace the old ones.
   - **Already up to date** — the content has not changed; no model call was made.
   - **Updated n summaries, m skipped (profile no longer exists)** — summaries of a deleted custom profile are kept as
     they are.
   - **Updated n of m summaries; the others failed**

The app compares a short fingerprint (a hash, not the text) of the new content with the one stored with each
summary, which is how it knows nothing changed.

### 8.7 Reuse of the downloaded text

If you summarize the **same** link or file again in the same session (for example with another profile), the app
reuses the text it already downloaded instead of fetching it again. Use **Update** when you want fresh content;
closing and reopening the app also starts fresh.

### 8.10 Ask about an entry in History

At the end of every History entry (below the summaries, on phones in the sheet, on tablets in the right pane) there
is the same box **Ask about this content**. Each entry has its own conversation. Every answered question is **kept**
with the entry and shown again whenever you open it (0.12.0); it stays until you delete it with the bin under its
answer (**Undo** for a few seconds). Deleting the entry deletes its questions too (**Undo** brings both back); removing
one summary of the entry, **Update** or summarizing again keeps the questions. The questions travel with the History sync (8.9) to your other devices (0.13.0). A question that is waiting or failed is not kept until it is
answered.

1. Open an entry and type your question; tap **Send question**.
2. The app uses the text it saved when the summary was made. For an entry made before this feature, or when the saved
   text was cleared, the first question **fetches the text again** from the link (a video's transcript, a web page,
   a document you can still open) and saves it, so the next questions are quick. Pasted-text entries use their own text.
3. If the text cannot be fetched (no network, the video was removed, YouTube refuses), the question shows the reason
   and a button **Answer from the summary instead**: the answer is then made from the stored summaries only and is
   marked **Answered from the summary only**. Next to it is **Try again**, which asks the same question again (also
   on the Home screen when a question fails).
4. **Long texts.** Each question sends the whole text. If the text is longer than the model's *context window*, it
   is shortened (the beginning is kept) and the answer says "The text was shortened to fit the model…". The window
   is the number you enter in *Settings → Select Model → Context window (tokens)* (`256000`, `256k` or `1M`; empty =
   automatic, the hint shows the window the app knows). For a model whose window is not known nothing is cut; if the
   model refuses the text as too long, the app tries once more with half of it. Above about 100,000 tokens a hint
   under the question box says how many tokens are sent with each question (that costs money and counts against
   a provider's tokens-per-minute limit), and the answer may take up to 5 minutes.

**Saved texts.** The text of each summary (transcript, article or document text, up to about 1 MB, roughly 20 hours of speech) is saved in a
private folder of the app, outside the backup and **not** in the sync files, snapshots or the backup folder. Another
device fetches it again the first time you ask there. *Settings → Saved texts* shows how many texts are saved and how
much space they take, lets you switch off **Keep the text of summaries** (nothing new is saved; questions on History
entries then fetch the text again every time, kept in memory only), **Clear saved texts** and **Export saved texts**
(one ZIP file with a readable text file per entry, a copy for you to keep; it is not needed for the app to work).
Deleting an entry deletes its saved text. A text longer than the limit is cut; an answer made from a cut text says so.

**Storage.** *Settings → Storage* shows what the app keeps on the phone: the History database, the saved texts and
the images (thumbnails and icons, up to 150 MB, with **Clear image cache**). At every start the app also tidies up:
it forgets deletions older than a year, deletes saved texts of entries that no longer exist and compacts the database
when more than a fifth of its file (or 5 MB) is free space left by deleted entries.

### 8.8 Export and import

- **Export:** *Settings → Export History* saves your YouTube video summaries to a file that can be imported again
  (**History exported**). Without any YouTube summaries the app says **There are no YouTube video summaries to
  export.**
- **Import:** *Settings → Import video summaries* reads a JSON backup (also from another app). Choose the file; the
  app shows **Imported n. Skipped m already in your history.** Videos already in History are skipped and original
  dates are kept. Files over 25 MB are refused (**This file is too large to import (25 MB maximum).**).

### 8.9 Sync History between your devices

*Settings → Sync between devices* keeps your History equal on all your devices (for example a phone and two
tablets) through a folder of your own cloud drive. It is **off** until you turn it on.

1. On the first device open *Settings → Sync between devices* and read what is written: your History entries with
   their summaries, links, pasted text and pins, the **questions you asked about them with the answers** (0.13.0), and the entries you deleted. API keys, settings and thumbnails are
   never written. The files are readable text files (one JSON object per line; the last line shows that the file is complete, so a file that was cut off is skipped and rewritten by its device), and anyone who can open that cloud account can read them. Older versions of the app (before 0.4.0) cannot read them: update every device.
2. Tap **Turn on**, give the device a name (for example **Phone**; empty uses the phone model) and tap **Choose
   folder**. In the picker open **Google Drive** (OneDrive and Dropbox should work through the same picker but are untested), create or open a folder such as
   *UTubeSummary sync*, and choose **Use this folder** and **Allow**. The cloud app must be installed and signed in.
3. The app checks the folder (it writes, lists, reads back and removes a small test file) and then runs the first
   sync. **Checking the folder and syncing…** goes away and the screen shows the result.
4. On every other device repeat steps 2 and 3 with the **same** folder (turn on one device at a time, starting with
   the one that has the most History). Each device writes its own file, so they never overwrite each other.
5. After that the sync runs **by itself**: when you open the app (unless it just synced, within 5 minutes), a minute
   after you change something (a new summary, a deletion, a pin), and at once when you leave the app with a change
   not yet synced. Without a network it waits until there is one. Android may delay it a few minutes when the
   phone is idle or the battery saver is on.
6. Tap **Sync now** whenever you want the devices to exchange changes right away. The line under it says when it
   last ran and what it did (**n new, m removed**, **Everything is up to date** or the error).

How devices are merged: entries of the same video, article or text become one entry; the **newest summary** wins
(whatever its profile, language or length) and the other one is dropped; the latest pin or unpin wins; a
deletion removes what was made before it (and is remembered for a year), but a summary made afterwards
brings the entry back. **Questions** (0.13.0) are joined by their id, so a question asked on one device shows under the
same entry on all devices; deleting one question (the bin under its answer) deletes it everywhere and it never comes
back; deleting an entry removes the questions asked before the deletion on every device. An older app version
(before 0.13.0) keeps syncing everything else and simply does not show the questions: update every device to see them.

**Snapshots and Restore.** After a successful sync, once a day, the app also saves a dated copy of your whole History
in the same folder (`snapshot-YYYY-MM-DD.json`). Only the 3 newest copies are kept; older ones are deleted by the
app, so a mistake that you notice after more than 3 days can only be undone from an export or the backup folder. Open them with *Settings → Sync between devices → Snapshots*. Tap a snapshot
to **Restore** it: the dialog names the day, the number of entries and the device that wrote it, and says what
happens. **Restore replaces the History of this device with the snapshot, and at the next sync (it runs at once) your
other devices follow:** entries that are not in the snapshot disappear everywhere. Before it replaces anything the
app keeps the History you had as **Before a restore** with the date and time of the restore (the list shows these
first, newest first), so a wrong restore can be undone by restoring that copy; the copies of the last 3 restores are
kept. Snapshots hold the questions too: a restore brings back the questions of the snapshot (they get the date of the restore) and
removes the others. Entries that were only on a device that had
not synced yet are not lost, and anything made after the restore is kept. Snapshots are plain, readable files like the
device files: delete any of them in the cloud drive whenever you want.

**Profiles travel too.** The profiles you created or edited (including edited built-in ones, and deleting or
resetting one) are written into the same files, so they appear on your other devices. The newest edit wins; the
Default profile's own settings and the profile selected on each device stay per device. Profiles are not part of the
snapshots.

**Other devices and Forget.** *Settings → Sync between devices → Other devices* lists the devices that use the folder
(name, when they last synced, how many entries). Tap one and confirm **Forget** to delete its file from the folder, for
example for a tablet you no longer use. First a sync merges everything that file holds into this device, so nothing
is lost, and what that device had deleted keeps travelling. If that device is still in use it writes its file again at
its next sync and comes back.

**Backup folder (a second cloud).** *Sync between devices → Backup folder* lets you choose another folder, for
example in OneDrive or Dropbox (untested) or a second Google account, that receives the same daily snapshots (the 3 newest,
once a day, after a successful sync). The folder is checked first and cannot be the sync folder. If the
sync folder is ever lost, open **Snapshots**: the backup folder's snapshots are listed in their own section and can
be restored in the same way. **Stop backing up** keeps the files that are already there.

Other settings: **Wi-Fi only** makes the automatic syncs wait for Wi-Fi (**Sync now** always works, on any network).
If a sync fails, the app does not retry on its own: the next automatic sync is the retry. When sync fails 3 times in a row, or fails and the last success is a day old, the **Home screen** shows a card "Sync is not working" with the reason and the time of the last success: **Open Sync** goes to the Sync screen, **Dismiss** hides it until the next failed sync, and a successful sync removes it. Tap **Folder** to choose
another folder (it is checked first), **This device** to rename it, **Turn off** to stop (also cancels a sync that
was waiting) (your History and the files in the folder stay). If a file was written by a newer version of the app
you see **Update the app on <device>**.

### 8.11 A new phone

The app does not take part in Android's backup and phone-to-phone transfer, so nothing moves by itself: **your
History comes back through the sync folder**, the rest you set again.

1. Install the app on the new phone and open it.
2. *Settings → Sync between devices → Turn on*, name the phone, and choose **the same cloud folder** as on the old
   phone. The first sync brings all your History (the old phone's file appears as another device).
3. *Sync between devices → Other devices*: tap the old phone and **Forget** it, once it is no longer used. Do this
   only when the old phone is retired: a phone that is still in use writes its file again at its next sync.
4. Move your **settings**: on the old phone *Settings → Data → Export settings* saves a file with the language,
   theme, providers (with their addresses), models, context windows, prompts and profiles; put the file on the
   new phone (cloud drive, cable) and use *Import settings* there. The file has **no API keys**, no BiliBili
   login and no sync setup. The confirmation lists what is replaced; there is no undo. The file contains your server
   addresses (for example Ollama) and your own prompts in plain text, so keep it private. Then enter your **API
   keys** again (*Settings → AI Provider*): they are encrypted with the phone's secure storage and never leave it.
   Your **profiles** also come with the sync (an import merges them: the newer edit wins).
5. The **saved texts** (for questions about old entries) stay on the old phone; the app fetches a text again the
   first time you ask about an entry. *Export saved texts* (*Settings → Saved texts*) makes a ZIP copy if you want
   to keep them.

Older Google backups of the app may still sit in your Google account; Android does not restore them into this app,
and you can delete them in the backup settings of your Google account.

---

## 9. Tablets and landscape

On a tablet, and on a phone in landscape (at least 600 dp wide), the app uses two columns:

- **History:** the list on the left; the selected entry on the right (no bottom sheet). With nothing selected the
  right side says **Select a summary to read it here**.
- **Home:** input and options on the left; the result and the question box on the right. Each side scrolls on its
  own.
- The instant dialog uses more of the height in landscape.
- If you rotate the phone, the open History entry stays open.

<img src="images/33-tablet-home.png" width="480" alt="Home on a tablet in landscape with the input on the left and the result on the right">

<img src="images/34-tablet-history.png" width="480" alt="History on a tablet in landscape with the list on the left and the open entry on the right">

On a phone in portrait nothing changes.

---

## 10. Every setting, one by one

Open **Settings** with the gear icon on Home. Use the **Search settings** bar at the top to find a setting by
name.

<img src="images/35-settings-top.png" width="260" alt="Settings: the search bar and the Language, Theme, Dynamic Color and Video thumbnails items, then AI items">

### 10.1 Display

| Setting | What it does |
|---|---|
| **Language** — *Choose a language* | Opens the **Android per-app language settings** where you choose the language of the app. This is the "App language". (The language of a *summary* is chosen on Home or in Advanced Summary Setup.) |
| **Theme** | Opens a dialog with **System**, **Light** and **Dark**. Tap one, then **OK**. |
| **Dynamic Color** | A switch: *Use colors from your wallpaper*. |
| **Video thumbnails** | A switch: *Show thumbnails in History, loaded from YouTube (about 10 KB each).* Also controls the video card (thumbnail, title, channel) on Home, above a summary and in History. Off means no request to YouTube's picture server and none for the title. |
| **Background notifications** | A switch: *Show a notification while a summary or question is running, and when it finishes while the app is closed.* Off still keeps the request running; only the notifications are missing. Android asks for the notification permission when you turn it on. |

<img src="images/36-theme-dialog.png" width="260" alt="Theme dialog with System, Light and Dark options">

### 10.2 AI

| Setting | What it does |
|---|---|
| **AI Provider** | Provider, address and key, see [2.2](#22-add-a-provider-with-an-api-key-openai-gemini-claude-and-so-on). The subtitle shows the active provider. |
| **Select Model** | The model of the active provider, see [2.4](#24-choose-and-manage-models). The subtitle shows the active model. The dialog also has **Context window (tokens)** for the selected model, see [8.10](#810-ask-about-an-entry-in-history). |
| **Advanced Summary Setup** | Base prompt, extra instruction, default language, length options, profiles, see [5.5](#55-advanced-summary-setup). |

### 10.3 Services

| Setting | What it does |
|---|---|
| **BiliBili Account** | Tap to log in (see [4.3](#43-a-bilibili-video)); long-press while logged in to log out (**Clear BiliBili Login**). |
| **Auto Extract Web Link** | A switch (on by default): *Automatically extract web link from shared content.* On: a link inside shared or pasted text ("Look at this: https://…") is found and that page is summarized. Off: only text that starts with the link counts as a link. |

### 10.4 Data

| Setting | What it does |
|---|---|
| **Import video summaries** | See [8.8](#88-export-and-import). |
| **Export History** | See [8.8](#88-export-and-import). |
| **Export settings** / **Import settings** | A settings file without API keys for a new phone, see [8.11](#811-a-new-phone). Import replaces the settings that are in the file after you confirm; keys, BiliBili login and sync setup stay as they are. |
| **Logs** | Writes the log of the app to files in a folder you choose (for example a folder in Downloads: Android does not allow the Downloads folder itself, so create or pick a folder inside it). You set the **level** (Error, Warning, Info, Debug), the **days** and the **size** to keep; the switch cannot be turned on before a folder is chosen. One file per day (`app-YYYY-MM-DD.log`); older files and, when the total is too large, the oldest files are deleted. At the **Debug** level the log also holds the model requests: the whole system prompt, the start and end of the text sent and the reply (the texts you summarize, never your API keys): anyone who can open the folder can read them. **Delete log files** removes them. |
| **Sync between devices** | Keeps your History equal on your devices through a cloud folder, see [8.9](#89-sync-history-between-your-devices). |

### 10.5 Help and about

| Setting | What it does |
|---|---|
| **Tutorial** | *Rewatch the Tutorial.* |
| **Open Source Code** | *Our GitHub repository.* |
| **Version** (bottom) | Shows the app version. Tap it to copy the app information, handy when you report a problem. |

<img src="images/37-settings-bottom.png" width="260" alt="Bottom of Settings: BiliBili Account, Auto Extract Web Link, Import, Export and the help items">

### 10.6 Search settings

Type in the **Search settings** bar. Matching settings appear in one list and work as normal (tap, switch). The
cross clears the search. **Nothing found** means no setting matches.

---

## 11. Privacy and your data

- There is **no analytics or tracking**.
- The text you summarize and the questions you ask go **only to the AI provider you configured**.
- Two optional requests go elsewhere: the reader service `r.jina.ai` (only when a website blocks the app) and
  YouTube's picture server for thumbnails and YouTube's public title service (`youtube.com/oembed`) for the title shown
  with them (switch both off with **Video thumbnails**).
- Your **History, profiles and settings stay on your device**. API keys and the BiliBili login are stored
  encrypted. The app is **not part of Android's backup** and phone-to-phone transfer (see 8.11 for a new phone).
- With each summary of a video or web page the app stores a short **fingerprint** (a hash, not the text) so
  **Update** can tell whether the source changed.
- Sharing, saving as a file and exporting only happen when you choose them.
- To remove your data, delete entries in History, remove the keys in *Settings → AI Provider*, log out of BiliBili,
  or clear the app's storage in the Android settings (this removes everything).

Details: [PRIVACY.md](../PRIVACY.md).

---

## 12. Troubleshooting

| What you see | Cause and what to do |
|---|---|
| **Invalid link: Summary not possible** | The text looks like a link but is not a usable address. Check the link or paste the text itself. |
| **No Transcript found** | The video has no subtitles. Try another video. |
| **YouTube does not give access to this video. It may be private, age-restricted, region-locked or removed.** | The video cannot be read without a YouTube login. |
| **Could not read this YouTube video. YouTube may have changed something…** | The app could not get the subtitles. Try again later or update the app. Tap **Show details** and include the text when you report it. |
| **Paywall detected, summarizing not possible.** | The page is behind a paywall or login. Paste the text instead. |
| **No Content** / **Provided medium is too short.** | There is nothing to summarize or the text is too short. |
| **Provided medium is too long.** / **This content is too long for the selected model. Choose a model with a larger context window and try again.** | Pick a model with a larger context window in *Select Model* (long videos and books need one). Nothing is cut off silently. |
| **Connection lost during the request. The provider may have closed it because the model is busy…** | The connection was closed before the answer arrived (a busy or free model on OpenRouter and similar providers is often cut after about 100 s of silence; this limit is not the app's). The app already sent the request a second time by itself (0.13.1: **Connection lost after N s, trying again…**). Try again later, choose another model or provider, or a shorter length. The log (*Settings → Data → Logs*) shows how many seconds each try ran and the exact error (`ModelRequest` lines). |
| **The request took too long. Try again later.** | A summary stops waiting after 1 minute for a video or web page, 3 minutes for a document or image, and 10 minutes for the answer of the model (a very slow local model or a very long text). Nothing was saved; tap the summarize button again, or choose a faster model. |
| **A log for a bug report** | Release builds hide links, file names and keys in the log (only the host of a site and the error stay). Check a log before you share it anyway. |
| **No Internet Connection** | Check your connection. Local servers (Ollama, LM Studio) must be reachable from the phone. |
| **Incorrect API key** / **Error with server, you have to provide an API key.** | Check the key in *Settings → AI Provider* and use **Test**. |
| **Access denied: The model or service cannot be accessed.** | Your key has no access to that model. Choose another model or check the plan of your provider. |
| **Model or endpoint not found. Please check the model name and the URL in Settings.** | A typo in the model name or the address. |
| **Server overloaded, try again later.** | Rate limit. Wait a moment or switch to another model or provider. |
| **AI service is currently unavailable. Please try again later.** | The provider has a problem. |
| **The saved API key can't be read anymore…** | Secure storage was reset (for example after a restore). Enter the key again. |
| **Couldn't store this securely on your device, so it was not saved.** | The phone's secure storage failed. Try again or restart the phone. |
| **The file could not be opened. Pick it again, or check that it is a valid file.** | Pick the file again; access may have ended. |
| **This file is not a valid video summaries backup.** / **The file could not be read.** | Wrong or damaged import file. |
| **The summary is in an unexpected language** | Choose the **Language** on Home explicitly instead of **Video language**. |
| **The summary is outdated** | Open the entry in History and tap **Update**. |
| **The app cannot write in this folder** / **This folder does not show the files…** / **The folder cannot be reached** (Sync) | Open the cloud app (Google Drive…) and check it is signed in and the folder still exists; choose the folder again (**Choose folder again**) or another folder. |
| **Access lost: tap to choose the folder again** (Sync screen, Folder or Backup folder) | Android no longer lets the app use the folder (after a restore, a revoked permission or a removed cloud app). Tap the row and choose the folder again; sync stays on and keeps its device name. |
| **The file … is a copy and was skipped** (Sync result) | A cloud drive made a copy of a sync file (`history-….json` with "(1)" or "copy" in the name) or the file belongs to another device than its name says. The app does not merge it. Delete the copy in the cloud app. |
| **The clock of … is about N minutes ahead** (Sync result) | That device's date or time is wrong, and with a clock that is ahead its changes win conflicts it should lose. Set the date and time to **automatic** on every device (the time zone does not matter: the app compares absolute times). |
| **The cloud folder did not answer in time.** (Sync screen) | The cloud app did not answer for 4 minutes (offline, signed out, stuck). Nothing was changed on this device; the next sync tries again. |
| **Sync failed: …** | The folder was not reachable (offline, signed out, folder removed). Nothing was changed on this device; the next automatic sync tries again, or tap **Sync now**. |
| **Restore failed: …** / **A sync is running…** / **Turn sync on first.** | Restore needs sync to be on and no sync running; the copy of the current History has to be written first, so the folder must be reachable and writable. Nothing was changed on this device; try again in a moment. |
| **Backup failed: …** (Sync screen, Backup folder) | The backup folder was not reachable (offline, signed out, folder removed). The sync itself is not affected; the next sync tries again, or choose the folder again. |
| A profile does not appear on the other device | Profiles travel with the next sync of both devices. If both devices had a different version of the same profile before this feature, one of them is chosen; edit it again to make your version the newest. |
| The Snapshots list is empty | The first snapshot is written after the next successful sync (one per day, from any of your devices). |
| A change does not sync by itself | Automatic syncs start a minute after a change, when you open or leave the app, and wait for a network (and for Wi-Fi with **Wi-Fi only**). Android can delay background work a few minutes in battery saver; tap **Sync now** to go at once. |
| The other device's changes do not appear | Tap **Sync now** on **both** devices; a cloud drive can take a minute to show a new file. Check that both use the same folder. |
| Text-to-speech messages | Install or update a speech engine in the Android settings. |

**Report a problem or an idea:** [GitHub issues](https://github.com/GeorgiosStamatis/UTubeSummary/issues). Tip:
**Show details** on an error gives the provider, model and cause without your API key.

---

## 13. Quick reference

### 13.1 I want to…

| I want to… | Do this |
|---|---|
| Summarize a link | Paste it on Home, tap the check button. |
| Summarize from YouTube without opening the app | Share → **Instant Summarize**. |
| Choose style and language before summarizing a shared link | Share → **UTubeSummary**, then change the chips on Home. |
| Use another model | Tap the badge at the top of Home, or long-press and drag. |
| Add my own prompt | *Settings → Advanced Summary Setup → Append Custom Prompt*. |
| Make a new style | *Settings → Advanced Summary Setup → Summarization profiles → +*. |
| Hide the length buttons | *Settings → Advanced Summary Setup → Use Length Options*. |
| Ask a follow-up question | The box **Ask about this content** under the summary, or at the end of a History entry. |
| See or clear the saved texts | *Settings → Saved texts*. |
| See how much space the app uses, clear the images | *Settings → Storage*. |
| Keep a copy of the saved texts | *Settings → Saved texts → Export saved texts*. |
| Refresh an old summary | History → entry → **Update**. |
| Remove several entries | Long-press an entry in History, tick more, tap the bin. |
| Move my videos to another phone | *Export History* on one phone, *Import video summaries* on the other. |
| Change the app language | *Settings → Language* (opens the Android setting). |
| See the tutorial again | *Settings → Tutorial*. |

### 13.2 Glossary

| Term | Meaning |
|---|---|
| **API key** | A secret text from your AI provider that lets the app use your account. |
| **Provider** | The company or server that runs the AI model (OpenAI, Gemini, Ollama, ...). |
| **Model** | The specific AI model, for example a "flash" or "mini" variant. |
| **Profile** | A base prompt that decides the style of a summary. |
| **Context window** | How much text a model can read at once. |
| **Transcript / subtitles** | The text of a video's speech that the app reads. |
| **Fingerprint** | A short hash of the downloaded content, used to detect changes. |
