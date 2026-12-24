# Privacy Policy for UTubeSummary

**Effective Date:** November 17, 2026

Thank you for using UTubeSummary ("the App"), a free and open-source app ("we," "us," or "
our"). This Privacy Policy explains how we collect, use, disclose, and safeguard your information
when you use our mobile application.

Please read this privacy policy carefully. If you do not agree with the terms of this privacy
policy, please do not access the application.

### 1. Information We Collect

We may collect information about you in a variety of ways. The information we may collect via the
Application depends on the content and materials you use.

#### A. Data You Provide to Us

We collect the content you provide to the App for the purpose of summarization. This includes:

* **Text and URLs:** Any text or article URLs you paste or share into the app.
* **Documents:** Documents (e.g., PDF, DOCX) that you upload to the app for summarization.
* **Images:** Images (e.g., JPG, PNG, WEBP) that you upload for analysis or summarization.
* **YouTube Video Links:** URLs to YouTube videos that you provide for summarization.

#### B. Data Collected Automatically

The App does not include analytics or crash-reporting services, and the developers do not collect
usage data. Your settings, API keys (stored encrypted on your device) and summary history stay on
your device. The App opts out of Android's backup and of phone-to-phone transfer, so none of it is
copied to your Google account or to a new phone by Android (the optional sync folder you choose is the
only way your History leaves the phone).

### 2. How We Use Your Information

Having accurate information permits us to provide you with a smooth, efficient, and customized
experience. Specifically, we use information collected about you via the Application to:

* **Provide Core Services:** To process and summarize the content (articles, documents, images,
  videos) you provide.

### 3. Sharing and Disclosure of Information

We do not sell your personal data. However, we may share the information we have collected about you
in certain situations.

#### A. Third-Party AI/LLM Providers

To provide the summarization feature, the content you submit (text, document content, image data, or
transcripts from YouTube videos) is sent to a third-party Large Language Model (LLM) service for
processing.

The current AI providers includes (not limited to): OpenAI, Google (Gemini API), Anthropic, etc..

We only send the data required for the summarization task.

We encourage you to review the privacy policy of our AI providers to understand how they handle
data.
You can find it
here:

- [OpenAI Privacy Policy](https://openai.com/policies/privacy-policy)
- [Google's Privacy Policy](https://policies.google.com/privacy)
- [Anthropic Privacy Policy](https://www.anthropics.com/privacy/)

#### B. Web Content Retrieval

To summarize an article, the App fetches the page directly from its website. If the site denies
access (e.g. HTTP 401/403 or anti-bot protection), the App may instead send the article URL to the
Jina Reader service (`r.jina.ai`) to retrieve the page text. See
[Jina AI's Privacy Policy](https://jina.ai/legal/).

#### C. Video Thumbnails and titles

If you keep the "Video thumbnails" option in Settings switched on, the History shows small
thumbnails of YouTube videos. They are downloaded from YouTube's image servers using the video
address, which tells that service which thumbnails your device requests. Switch the option off and
no such requests are made.

The same option controls a card with the thumbnail, title and channel of a YouTube link on the
Home screen, above a summary and in the History. The title and channel are fetched from YouTube's
public oEmbed address (`youtube.com/oembed`) as soon as a YouTube link is in the input box, before
you tap Summarize, so YouTube learns that link even if you never summarize it. Nothing is stored
beyond a short in-memory list. Switch the option off and neither request is made.

While a summary or question runs, the App shows an ongoing notification (and "ready" or "failed"
notifications) on your device. These notifications are local: nothing is sent anywhere. The notification
text can contain the video title or the error message.

#### C2. Log files (optional, off by default)

If you switch on **Logs** in Settings → Data, the App writes its log into files (one per day) in a folder you choose
with Android's folder picker, for example a folder in Downloads. You choose the level (Error, Warning, Info, Debug)
and how many days and megabytes are kept; older files are deleted automatically. Links, file names and keys are hidden
in the entries, except at the **Debug** level, which also records the instructions the App sends to your AI provider,
the start and end of the text and the provider's reply. These entries contain the texts you summarize, never your API
keys. Nothing leaves the device: the folder is on your phone, and anyone or any app that can open it can read the files.
**Delete log files** removes them; the files are not part of any backup or sync.

#### D. Syncing History Between Your Devices (optional, off by default)

If you turn on **Sync between devices** in Settings, the App writes your History into a folder of
your own cloud drive that you choose with Android's file picker (for example in Google Drive). The files
are plain, readable text files with one JSON object per line (`history-<device>.json`, one per device, the last line shows the file is complete) and contain your History entries
with their summaries, source links, pasted text, pins and the entries you deleted (to carry the
deletion to your other devices). API keys, settings and thumbnails are not written (custom profiles are, see below). The files are
read and written through your cloud provider's own app; the developers receive nothing. After you turn it
on, the sync starts by itself (when you open or leave the App and shortly after a change) as a short background
job of Android's WorkManager; it sends the same files as **Sync now** and nothing else, and you can limit it to
Wi-Fi. Once a day it also writes a dated copy of the whole History into the same folder (`snapshot-<date>.json`; the
newest 3 are kept, and the copies kept before the last 3 restores); they contain the same
data as the device files and you can delete them in the cloud drive at any time. The files also contain your custom
and edited summary profiles (their names and prompts). If you choose an optional backup folder in another cloud, the
daily snapshots are also written there, so that cloud account holds a second readable copy of your History. Anyone who can open
that cloud account can read the files, and the cloud provider handles them under its own policy. Turn the
option off at any time (the files stay in the folder until you delete them there).

#### E. By Law or to Protect Rights

We may disclose your information if required to do so by law or in the good faith belief that such
action is necessary to (i) comply with a legal obligation, (ii) protect and defend our rights or
property, or (iii) protect the personal safety of users of the Application or the public.

### 4. Data Retention and Security

* **What stays on your device:** unless you turn on syncing (section 3.D), your History (including pinned entries and every summary kept for
  an item), summarization profiles (including ones you create or import), the chosen summary
  language and your other settings are stored only on your device.
  With each summary of a video or web page the App also stores a short fingerprint (a hash, not the
  text) of the content it was made from, so that "Update" can tell whether the source has changed.
* **Saved texts (for questions about History entries):** the App saves the text it extracted for a summary
  (a video transcript, an article, the text of a document) in a private folder of the App on your device, so you can
  ask questions about the entry later (up to about 300 KB per entry). This folder is excluded from Android's cloud
  backup and from device transfer, is never part of the sync files, the snapshots or the backup folder, and a text is
  deleted together with its entry. The text leaves your device only when you ask a question, and then only to the AI
  provider you configured, together with your question. In *Settings, Saved texts* you can switch the saving off and
  clear all saved texts at any time.
* **Questions and answers (about your History entries):** every answered question is stored on your device
  together with its answer, the date and the provider and model that answered, and shown again with the entry; the
  History search looks into them. They are deleted with the entry or with the delete button under an answer. They
  leave your device inside a question you ask (earlier answers are sent as context) to the AI provider you
  configured, and, when you turn on syncing (section 3.D), in your sync files and snapshots (and the backup folder, if you set one), where anyone who can
  open that cloud folder can read them.
* **Things you start yourself:** sharing a summary or a profile, saving a summary as a Markdown file
  and exporting your History happen only when you choose them, and the file or text goes only where
  you send it. The App does not upload these.

* **Retention:** The developers operate no servers and receive none of your content. Summaries are
  stored in the App's history on your device until you delete them. Content sent to third-party
  services (section 3) is handled under those services' own policies.
* **Security:** We use administrative, technical, and physical security measures to help protect
  your information. While we have taken reasonable steps to secure the information you provide to
  us, please be aware that despite our efforts, no security measures are perfect or impenetrable.

### 5. Children's Privacy

Our service is not intended for or directed at children under the age of 13. We do not knowingly
collect personally identifiable information from children under 13. If we become aware that we have
collected personal information from a child under 13, we will take steps to delete such information
from our files as soon as possible.

### 6. Changes to This Privacy Policy

We may update this Privacy Policy from time to time. We will notify you of any changes by posting
the new Privacy Policy on this page and updating the "Effective Date" at the top. You are advised to
review this Privacy Policy periodically for any changes.

### 7. Contact Us

If you have questions or comments about this Privacy Policy, please contact us at:

https://github.com/GeorgiosStamatis/UTubeSummary/issues
