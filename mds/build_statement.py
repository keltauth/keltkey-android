"""Builds KeltKey's FIDO MDS metadata statement from the portal's "Sample FIDO2 Non-CTAP" template.

    python3 mds/build_statement.py mds/logo-tiny-ps.svg mds/metadata-statement.json
"""
import base64
import re
import json
import sys

logo_path, out_path = sys.argv[1], sys.argv[2]
logo = 'data:image/svg+xml;base64,' + base64.b64encode(open(logo_path, 'rb').read()).decode('ascii')

description = ("KeltKey for Android, passkeys bound to the phone, with every key kept in its "
               "StrongBox security chip or trusted execution environment")
# The portal rejects any character other than letters, digits, spaces and commas ("non-English characters").
assert re.fullmatch(r"[A-Za-z0-9 ,]+", description) and len(description) <= 200

# One entry per language folder of the app (i18n/LANGUAGES.md), using its terms for passkeys, StrongBox and TEE.
# The English folders (en-GB, en-CA) are left out: their text equals `description`.
ALTERNATIVE_DESCRIPTIONS = {
    "ar": "KeltKey لنظام Android: مفاتيح مرور مرتبطة بالجهاز، ويُحفظ كل مفتاح في شريحة الأمان (StrongBox) في الهاتف أو في بيئة التنفيذ الموثوقة (TEE) فيه",
    "ca-ES": "KeltKey per a Android: claus d’accés vinculades al dispositiu; cada clau es desa al xip de seguretat (StrongBox) del telèfon o al seu entorn d’execució de confiança (TEE)",
    "cs-CZ": "KeltKey pro Android: přístupové klíče vázané na zařízení; každý klíč je uložen v bezpečnostním čipu (StrongBox) telefonu nebo v jeho důvěryhodném prostředí pro spouštění (TEE)",
    "da-DK": "KeltKey til Android: enhedsbundne adgangsnøgler; hver nøgle opbevares i telefonens sikkerhedschip (StrongBox) eller i dens pålidelige eksekveringsmiljø (TEE)",
    "de-CH": "KeltKey für Android: gerätegebundene Passkeys; jeder Schlüssel liegt im Sicherheitschip (StrongBox) des Smartphones oder in seiner vertrauenswürdigen Ausführungsumgebung (TEE)",
    "de-DE": "KeltKey für Android: gerätegebundene Passkeys; jeder Schlüssel liegt im Sicherheitschip (StrongBox) des Smartphones oder in seiner vertrauenswürdigen Ausführungsumgebung (TEE)",
    "el-GR": "KeltKey για Android: κλειδιά πρόσβασης δεσμευμένα στη συσκευή· κάθε κλειδί φυλάσσεται στο τσιπ ασφαλείας (StrongBox) του τηλεφώνου ή στο αξιόπιστο περιβάλλον εκτέλεσης (TEE) του",
    "es-ES": "KeltKey para Android: llaves de acceso vinculadas al dispositivo; cada clave se guarda en el chip de seguridad (StrongBox) del teléfono o en su entorno de ejecución confiable (TEE)",
    "es-US": "KeltKey para Android: llaves de acceso vinculadas al dispositivo; cada clave se guarda en el chip de seguridad (StrongBox) del teléfono o en su entorno de ejecución confiable (TEE)",
    "fi-FI": "KeltKey Androidille: laitteeseen sidotut avainkoodit; jokainen avain säilytetään puhelimen suojaussirussa (StrongBox) tai sen luotetussa suoritusympäristössä (TEE)",
    "fr-CA": "KeltKey pour Android\u00a0: clés d’accès liées à l’appareil; chaque clé est conservée dans la puce de sécurité (StrongBox) du téléphone ou dans son environnement d’exécution sécurisé (TEE)",
    "fr-FR": "KeltKey pour Android\u00a0: clés d’accès liées à l’appareil\u00a0; chaque clé est conservée dans la puce de sécurité (StrongBox) du téléphone ou dans son environnement d’exécution sécurisé (TEE)",
    "he-IL": "KeltKey ל-Android: מפתחות גישה שקשורים למכשיר; כל מפתח שמור בשבב האבטחה (StrongBox) של הטלפון או בסביבת המחשוב האמינה (TEE) שלו",
    "hu-HU": "KeltKey Androidra: eszközhöz kötött azonosítókulcsok; minden kulcs a telefon biztonsági chipjében (StrongBox) vagy megbízható végrehajtási környezetében (TEE) tárolódik",
    "id-ID": "KeltKey untuk Android: kunci sandi yang terikat ke perangkat; setiap kunci disimpan di chip keamanan (StrongBox) ponsel atau di Trusted Execution Environment (TEE) ponsel",
    "it-IT": "KeltKey per Android: passkey vincolate al dispositivo; ogni chiave è conservata nel chip di sicurezza (StrongBox) del telefono o nel suo Trusted Execution Environment (TEE)",
    "ja-JP": "Android 向け KeltKey：デバイスにバインドされたパスキー。すべての鍵をスマートフォンのセキュリティ チップ（StrongBox）またはその Trusted Execution Environment（TEE）に保管します",
    "ko-KR": "Android용 KeltKey: 기기에 바인딩된 패스키. 모든 키를 휴대전화의 보안 칩(StrongBox) 또는 신뢰할 수 있는 실행 환경(TEE)에 보관합니다",
    "nb-NO": "KeltKey for Android: enhetsbundne passnøkler; hver nøkkel oppbevares i sikkerhetsbrikken (StrongBox) på telefonen eller i det pålitelige kjøremiljøet (TEE)",
    "nl-NL": "KeltKey voor Android: apparaatgebonden toegangssleutels; elke sleutel wordt bewaard in de beveiligingschip (StrongBox) van de telefoon of in de vertrouwde uitvoeringsomgeving (TEE) ervan",
    "pl-PL": "KeltKey na Androida: klucze dostępu powiązane z urządzeniem; każdy klucz jest przechowywany w module zabezpieczeń (StrongBox) telefonu lub w jego zaufanym środowisku wykonawczym (TEE)",
    "pt-BR": "KeltKey para Android: chaves de acesso vinculadas ao dispositivo; cada chave fica armazenada no chip de segurança (StrongBox) do smartphone ou no ambiente de execução confiável (TEE) dele",
    "pt-PT": "KeltKey para Android: chaves de acesso associadas ao dispositivo; cada chave é guardada no chip de segurança (StrongBox) do telemóvel ou no seu ambiente de execução fidedigno (TEE)",
    "ro-RO": "KeltKey pentru Android: chei de acces legate de dispozitiv; fiecare cheie este păstrată în cipul de securitate (StrongBox) al telefonului sau în mediul său de execuție de încredere (TEE)",
    "sk-SK": "KeltKey pre Android: prístupové kľúče viazané na zariadenie; každý kľúč je uložený v bezpečnostnom čipe (StrongBox) telefónu alebo v jeho dôveryhodnom prostredí na vykonávanie (TEE)",
    "sv-SE": "KeltKey för Android: enhetsbundna nycklar; varje nyckel förvaras i telefonens säkerhetschip (StrongBox) eller i dess betrodda körmiljö (TEE)",
    "tr-TR": "Android için KeltKey: cihaza bağlı geçiş anahtarları; her anahtar telefonun güvenlik çipinde (StrongBox) ya da güvenilir yürütme ortamında (TEE) saklanır",
    "uk-UA": "KeltKey для Android: прив’язані до пристрою ключі доступу; кожен ключ зберігається в чипі безпеки (StrongBox) телефона або в його довіреному середовищі виконання (TEE)",
    "vi-VN": "KeltKey cho Android: khoá truy cập gắn với thiết bị; mọi khoá đều được giữ trong chip bảo mật (StrongBox) của điện thoại hoặc trong môi trường thực thi đáng tin cậy (TEE) của điện thoại",
    "zh-CN": "适用于 Android 的 KeltKey：绑定设备的通行密钥，每个密钥都存放在手机的安全芯片（StrongBox）或其可信执行环境（TEE）中",
    "zh-HK": "適用於 Android 的 KeltKey：綁定裝置的密鑰，每個金鑰都存放在手機的安全芯片 (StrongBox) 或其可信執行環境 (TEE) 中",
    "zh-TW": "適用於 Android 的 KeltKey：綁定裝置的密碼金鑰，每個金鑰都存放在手機的安全晶片 (StrongBox) 或其受信任的執行環境 (TEE) 中",
}

AAGUID = "a3b129e7-c506-4636-93af-f263c305f1dd"  # app/src/main/java/app/keltkey/webauthn/WebAuthn.kt

statement = {
    "authenticatorVersion": 1,
    "upv": [],
    "tcDisplay": [],
    "attestationRootCertificates": [],
    "matcherProtection": ["tee"],
    "keyProtection": ["hardware", "tee", "secure_element"],
    "authenticationAlgorithms": ["secp256r1_ecdsa_sha256_raw"],
    "publicKeyAlgAndEncodings": ["cose"],
    "legalHeader": "Submission of this statement and retrieval and use of this statement indicates acceptance "
                   "of the appropriate agreement located at https://fidoalliance.org/metadata/metadata-legal-terms/.",
    "aaguid": AAGUID,
    "friendlyNames": {"en-US": "KeltKey"},
    "description": description,
    "alternativeDescriptions": ALTERNATIVE_DESCRIPTIONS,
    "protocolFamily": "fido2",
    "schema": 3,
    "providerLogoDark": logo,
    "providerLogoLight": logo,
    "attestationTypes": ["none"],
    "userVerificationDetails": [
        [{"userVerificationMethod": "fingerprint_internal"}],
        [{"userVerificationMethod": "faceprint_internal"}],
        [{"userVerificationMethod": "passcode_internal", "caDesc": {"base": 10, "minLength": 4}}],
        [{"userVerificationMethod": "pattern_internal", "paDesc": {"minComplexity": 1624}}],
    ],
    "isFreshUserVerificationRequired": True,
    "cryptoStrength": 128,
    "multiDeviceCredentialSupport": "unsupported",
    # Required by the portal for FIDO2. Only values that are true for KeltKey; the AAGUID without dashes.
    "authenticatorGetInfo": {
        "versions": ["FIDO_2_0"],
        "aaguid": AAGUID.replace("-", ""),
        "options": {"plat": True, "rk": True, "up": True, "uv": True},
        "algorithms": [{"type": "public-key", "alg": -7}],
    },
}
for desc in statement["alternativeDescriptions"].values():
    assert len(desc) <= 200
with open(out_path, 'w', encoding='utf-8') as f:
    json.dump(statement, f, ensure_ascii=False, indent=2)
    f.write('\n')
