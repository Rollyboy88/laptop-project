#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#define WIN32_LEAN_AND_MEAN

#include <windows.h>
#include <unknwn.h>
#include <initguid.h>
#include <credentialprovider.h>
#include <wincred.h>
#include <ntsecapi.h>
#include <sddl.h>
#include <shlwapi.h>
#include <strsafe.h>
#include <stdint.h>

#pragma comment(lib, "credui.lib")
#pragma comment(lib, "secur32.lib")
#pragma comment(lib, "advapi32.lib")
#pragma comment(lib, "ole32.lib")
#pragma comment(lib, "shlwapi.lib")

// {7E4B2A91-3C8F-4A1D-9B2E-5F8A1C4D7E20}
DEFINE_GUID(CLSID_LaptopKeyCredProvider,
    0x7e4b2a91, 0x3c8f, 0x4a1d, 0x9b, 0x2e, 0x5f, 0x8a, 0x1c, 0x4d, 0x7e, 0x20);

static const wchar_t* PIPE_NAME = L"\\\\.\\pipe\\LaptopKeyCredPipe";
static const uint32_t MAGIC_UNLOCK = 0x4C4B554E; // 'LKUN'
static const uint32_t MAGIC_ACK    = 0x4C4B4143; // 'LKAC'

#pragma pack(push, 1)
struct UnlockRequestPacket {
    uint32_t magic;
    wchar_t username[256];
    wchar_t password[256];
};

struct UnlockAckPacket {
    uint32_t magic;
    uint32_t accepted;
};
#pragma pack(pop)

static LONG g_cRefDll = 0;

static void DllAddRef() { InterlockedIncrement(&g_cRefDll); }
static void DllRelease() { InterlockedDecrement(&g_cRefDll); }

static HRESULT AllocCoTaskString(const wchar_t* src, wchar_t** dst) {
    if (!dst) return E_POINTER;
    *dst = nullptr;
    if (!src) src = L"";
    size_t len = wcslen(src) + 1;
    wchar_t* buf = static_cast<wchar_t*>(CoTaskMemAlloc(len * sizeof(wchar_t)));
    if (!buf) return E_OUTOFMEMORY;
    StringCchCopyW(buf, len, src);
    *dst = buf;
    return S_OK;
}

static ULONG LookupNegotiatePackage() {
    HANDLE hLsa = nullptr;
    if (LsaConnectUntrusted(&hLsa) != 0 || !hLsa) {
        return 0;
    }
    ULONG pkgId = 0;
    LSA_STRING pkgName;
    char nameBuf[] = "Negotiate";
    pkgName.Buffer = nameBuf;
    pkgName.Length = static_cast<USHORT>(strlen(nameBuf));
    pkgName.MaximumLength = pkgName.Length + 1;

    if (LsaLookupAuthenticationPackage(hLsa, &pkgName, &pkgId) != 0) {
        char kerbBuf[] = "Kerberos";
        pkgName.Buffer = kerbBuf;
        pkgName.Length = static_cast<USHORT>(strlen(kerbBuf));
        pkgName.MaximumLength = pkgName.Length + 1;
        LsaLookupAuthenticationPackage(hLsa, &pkgName, &pkgId);
    }
    LsaDeregisterLogonProcess(hLsa);
    return pkgId;
}

class LaptopKeyCredential : public ICredentialProviderCredential {
public:
    LaptopKeyCredential() : m_cRef(1), m_consumed(0) {
        DllAddRef();
        ZeroMemory(m_username, sizeof(m_username));
        ZeroMemory(m_password, sizeof(m_password));
    }

    virtual ~LaptopKeyCredential() {
        ClearCredentials();
        DllRelease();
    }

    void SetCredentials(const wchar_t* user, const wchar_t* pass) {
        StringCchCopyW(m_username, ARRAYSIZE(m_username), user ? user : L"");
        StringCchCopyW(m_password, ARRAYSIZE(m_password), pass ? pass : L"");
        InterlockedExchange(&m_consumed, 0);
    }

    bool IsConsumed() const {
        return InterlockedCompareExchange(const_cast<LONG*>(&m_consumed), 0, 0) != 0;
    }

    void ClearCredentials() {
        SecureZeroMemory(m_username, sizeof(m_username));
        SecureZeroMemory(m_password, sizeof(m_password));
        InterlockedExchange(&m_consumed, 1);
    }

    // IUnknown
    IFACEMETHODIMP_(ULONG) AddRef() override {
        return InterlockedIncrement(&m_cRef);
    }

    IFACEMETHODIMP_(ULONG) Release() override {
        LONG count = InterlockedDecrement(&m_cRef);
        if (count == 0) {
            delete this;
        }
        return count;
    }

    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override {
        if (!ppv) return E_INVALIDARG;
        *ppv = nullptr;
        if (IsEqualIID(riid, IID_IUnknown) || IsEqualIID(riid, IID_ICredentialProviderCredential)) {
            *ppv = static_cast<ICredentialProviderCredential*>(this);
            AddRef();
            return S_OK;
        }
        return E_NOINTERFACE;
    }

    // ICredentialProviderCredential
    IFACEMETHODIMP Advise(ICredentialProviderCredentialEvents*) override { return S_OK; }
    IFACEMETHODIMP UnAdvise() override { return S_OK; }
    IFACEMETHODIMP SetSelected(BOOL* pbAutoLogon) override {
        if (pbAutoLogon) *pbAutoLogon = TRUE;
        return S_OK;
    }
    IFACEMETHODIMP SetDeselected() override { return S_OK; }

    IFACEMETHODIMP GetFieldState(
        DWORD dwFieldID,
        CREDENTIAL_PROVIDER_FIELD_STATE* pcpfs,
        CREDENTIAL_PROVIDER_FIELD_INTERACTIVE_STATE* pcpfis
    ) override {
        if (!pcpfs || !pcpfis) return E_INVALIDARG;
        *pcpfis = CPFIS_NONE;
        if (dwFieldID == 0 || dwFieldID == 1) {
            *pcpfs = CPFS_DISPLAY_IN_SELECTED_TILE;
            return S_OK;
        }
        return E_INVALIDARG;
    }

    IFACEMETHODIMP GetStringValue(DWORD dwFieldID, PWSTR* ppwsz) override {
        if (dwFieldID == 0) return AllocCoTaskString(L"Laptop Key Unlock", ppwsz);
        if (dwFieldID == 1) return AllocCoTaskString(L"Unlock", ppwsz);
        return E_INVALIDARG;
    }

    IFACEMETHODIMP GetBitmapValue(DWORD, HBITMAP* phbmp) override {
        if (phbmp) *phbmp = nullptr;
        return E_NOTIMPL;
    }

    IFACEMETHODIMP GetCheckboxValue(DWORD, BOOL*, PWSTR*) override { return E_NOTIMPL; }
    IFACEMETHODIMP GetSubmitButtonValue(DWORD dwFieldID, DWORD* pdwAdjacentTo) override {
        if (dwFieldID == 1 && pdwAdjacentTo) {
            *pdwAdjacentTo = 0;
            return S_OK;
        }
        return E_NOTIMPL;
    }

    IFACEMETHODIMP GetComboBoxValueCount(DWORD, DWORD*, DWORD*) override { return E_NOTIMPL; }
    IFACEMETHODIMP GetComboBoxValueAt(DWORD, DWORD, PWSTR*) override { return E_NOTIMPL; }
    IFACEMETHODIMP SetStringValue(DWORD, PCWSTR) override { return E_NOTIMPL; }
    IFACEMETHODIMP SetCheckboxValue(DWORD, BOOL) override { return E_NOTIMPL; }
    IFACEMETHODIMP SetComboBoxSelectedValue(DWORD, DWORD) override { return E_NOTIMPL; }
    IFACEMETHODIMP CommandLinkClicked(DWORD) override { return E_NOTIMPL; }

    IFACEMETHODIMP GetSerialization(
        CREDENTIAL_PROVIDER_GET_SERIALIZATION_RESPONSE* pcpgsr,
        CREDENTIAL_PROVIDER_CREDENTIAL_SERIALIZATION* pcpcs,
        PWSTR* ppwszOptionalStatusText,
        CREDENTIAL_PROVIDER_STATUS_ICON* pcpsiOptionalStatusIcon
    ) override {
        if (!pcpgsr || !pcpcs) return E_INVALIDARG;

        *pcpgsr = CPGSR_NO_CREDENTIAL_NOT_FINISHED;
        if (ppwszOptionalStatusText) *ppwszOptionalStatusText = nullptr;
        if (pcpsiOptionalStatusIcon) *pcpsiOptionalStatusIcon = CPSI_NONE;

        if (m_username[0] == L'\0') {
            return E_FAIL;
        }

        DWORD cbPacked = 0;
        CredPackAuthenticationBufferW(0, m_username, m_password, nullptr, &cbPacked);
        if (cbPacked == 0) {
            ClearCredentials();
            return HRESULT_FROM_WIN32(GetLastError());
        }

        BYTE* pbPacked = static_cast<BYTE*>(CoTaskMemAlloc(cbPacked));
        if (!pbPacked) {
            ClearCredentials();
            return E_OUTOFMEMORY;
        }

        if (!CredPackAuthenticationBufferW(0, m_username, m_password, pbPacked, &cbPacked)) {
            DWORD err = GetLastError();
            CoTaskMemFree(pbPacked);
            ClearCredentials();
            return HRESULT_FROM_WIN32(err);
        }

        pcpcs->ulAuthenticationPackage = LookupNegotiatePackage();
        pcpcs->clsidCredentialProvider = CLSID_PasswordCredentialProvider;
        pcpcs->rgbSerialization = pbPacked;
        pcpcs->cbSerialization = cbPacked;

        ClearCredentials();
        *pcpgsr = CPGSR_RETURN_CREDENTIAL_FINISHED;
        return S_OK;
    }

    IFACEMETHODIMP ReportResult(
        NTSTATUS,
        NTSTATUS,
        PWSTR* ppwszOptionalStatusText,
        CREDENTIAL_PROVIDER_STATUS_ICON* pcpsiOptionalStatusIcon
    ) override {
        if (ppwszOptionalStatusText) *ppwszOptionalStatusText = nullptr;
        if (pcpsiOptionalStatusIcon) *pcpsiOptionalStatusIcon = CPSI_NONE;
        return S_OK;
    }

private:
    LONG m_cRef;
    LONG m_consumed;
    wchar_t m_username[256];
    wchar_t m_password[256];
};

class LaptopKeyProvider : public ICredentialProvider {
public:
    LaptopKeyProvider()
        : m_cRef(1),
          m_pEvents(nullptr),
          m_upAdviseContext(0),
          m_pCred(nullptr),
          m_hasPending(false),
          m_stopRequested(false),
          m_hThread(nullptr),
          m_hStopEvent(nullptr) {
        DllAddRef();
        InitializeCriticalSection(&m_cs);
        m_hStopEvent = CreateEventW(nullptr, TRUE, FALSE, nullptr);
    }

    virtual ~LaptopKeyProvider() {
        StopPipeThread();
        EnterCriticalSection(&m_cs);
        if (m_pCred) {
            m_pCred->Release();
            m_pCred = nullptr;
        }
        if (m_pEvents) {
            m_pEvents->Release();
            m_pEvents = nullptr;
        }
        LeaveCriticalSection(&m_cs);
        if (m_hStopEvent) {
            CloseHandle(m_hStopEvent);
            m_hStopEvent = nullptr;
        }
        DeleteCriticalSection(&m_cs);
        DllRelease();
    }

    // IUnknown
    IFACEMETHODIMP_(ULONG) AddRef() override {
        return InterlockedIncrement(&m_cRef);
    }

    IFACEMETHODIMP_(ULONG) Release() override {
        LONG count = InterlockedDecrement(&m_cRef);
        if (count == 0) {
            delete this;
        }
        return count;
    }

    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override {
        if (!ppv) return E_INVALIDARG;
        *ppv = nullptr;
        if (IsEqualIID(riid, IID_IUnknown) || IsEqualIID(riid, IID_ICredentialProvider)) {
            *ppv = static_cast<ICredentialProvider*>(this);
            AddRef();
            return S_OK;
        }
        return E_NOINTERFACE;
    }

    // ICredentialProvider
    IFACEMETHODIMP SetUsageScenario(CREDENTIAL_PROVIDER_USAGE_SCENARIO cpus, DWORD) override {
        switch (cpus) {
            case CPUS_LOGON:
            case CPUS_UNLOCK_WORKSTATION:
                StartPipeThread();
                return S_OK;
            default:
                return E_NOTIMPL;
        }
    }

    IFACEMETHODIMP SetSerialization(const CREDENTIAL_PROVIDER_CREDENTIAL_SERIALIZATION*) override {
        return E_NOTIMPL;
    }

    IFACEMETHODIMP Advise(ICredentialProviderEvents* pcpe, UINT_PTR upAdviseContext) override {
        EnterCriticalSection(&m_cs);
        if (m_pEvents) {
            m_pEvents->Release();
            m_pEvents = nullptr;
        }
        if (pcpe) {
            m_pEvents = pcpe;
            m_pEvents->AddRef();
            m_upAdviseContext = upAdviseContext;
        }
        LeaveCriticalSection(&m_cs);
        return S_OK;
    }

    IFACEMETHODIMP UnAdvise() override {
        EnterCriticalSection(&m_cs);
        if (m_pEvents) {
            m_pEvents->Release();
            m_pEvents = nullptr;
        }
        m_upAdviseContext = 0;
        LeaveCriticalSection(&m_cs);
        return S_OK;
    }

    IFACEMETHODIMP GetFieldDescriptorCount(DWORD* pdwCount) override {
        if (!pdwCount) return E_INVALIDARG;
        *pdwCount = 2;
        return S_OK;
    }

    IFACEMETHODIMP GetFieldDescriptorAt(DWORD dwIndex, CREDENTIAL_PROVIDER_FIELD_DESCRIPTOR** ppcpfd) override {
        if (!ppcpfd) return E_INVALIDARG;
        *ppcpfd = nullptr;
        if (dwIndex > 1) return E_INVALIDARG;

        CREDENTIAL_PROVIDER_FIELD_DESCRIPTOR* desc =
            static_cast<CREDENTIAL_PROVIDER_FIELD_DESCRIPTOR*>(
                CoTaskMemAlloc(sizeof(CREDENTIAL_PROVIDER_FIELD_DESCRIPTOR))
            );
        if (!desc) return E_OUTOFMEMORY;

        desc->dwFieldID = dwIndex;
        desc->guidFieldType = GUID_NULL;
        if (dwIndex == 0) {
            desc->cpft = CPFT_LARGE_TEXT;
            AllocCoTaskString(L"Laptop Key", &desc->pszLabel);
        } else {
            desc->cpft = CPFT_SUBMIT_BUTTON;
            AllocCoTaskString(L"Unlock", &desc->pszLabel);
        }
        *ppcpfd = desc;
        return S_OK;
    }

    IFACEMETHODIMP GetCredentialCount(
        DWORD* pdwCount,
        DWORD* pdwDefault,
        BOOL* pbAutoLogonWithDefault
    ) override {
        if (!pdwCount || !pdwDefault || !pbAutoLogonWithDefault) return E_INVALIDARG;
        EnterCriticalSection(&m_cs);
        if (m_hasPending && m_pCred && !m_pCred->IsConsumed()) {
            *pdwCount = 1;
            *pdwDefault = 0;
            *pbAutoLogonWithDefault = TRUE;
        } else {
            m_hasPending = false;
            *pdwCount = 0;
            *pdwDefault = CREDENTIAL_PROVIDER_NO_DEFAULT;
            *pbAutoLogonWithDefault = FALSE;
        }
        LeaveCriticalSection(&m_cs);
        return S_OK;
    }

    IFACEMETHODIMP GetCredentialAt(DWORD dwIndex, ICredentialProviderCredential** ppcpc) override {
        if (!ppcpc) return E_INVALIDARG;
        *ppcpc = nullptr;
        if (dwIndex != 0) return E_INVALIDARG;

        EnterCriticalSection(&m_cs);
        HRESULT hr = E_FAIL;
        if (m_hasPending && m_pCred && !m_pCred->IsConsumed()) {
            *ppcpc = m_pCred;
            m_pCred->AddRef();
            hr = S_OK;
        }
        LeaveCriticalSection(&m_cs);
        return hr;
    }

private:
    void StartPipeThread() {
        EnterCriticalSection(&m_cs);
        if (!m_hThread) {
            m_stopRequested = false;
            ResetEvent(m_hStopEvent);
            m_hThread = CreateThread(nullptr, 0, PipeThreadProc, this, 0, nullptr);
        }
        LeaveCriticalSection(&m_cs);
    }

    void StopPipeThread() {
        m_stopRequested = true;
        if (m_hStopEvent) SetEvent(m_hStopEvent);
        if (m_hThread) {
            // Wake blocking ConnectNamedPipe if waiting
            HANDLE hPoke = CreateFileW(PIPE_NAME, GENERIC_READ | GENERIC_WRITE, 0, nullptr, OPEN_EXISTING, 0, nullptr);
            if (hPoke != INVALID_HANDLE_VALUE) {
                CloseHandle(hPoke);
            }
            WaitForSingleObject(m_hThread, 2000);
            CloseHandle(m_hThread);
            m_hThread = nullptr;
        }
    }

    static DWORD WINAPI PipeThreadProc(LPVOID param) {
        static_cast<LaptopKeyProvider*>(param)->RunPipeLoop();
        return 0;
    }

    void RunPipeLoop() {
        // Allow SYSTEM, Administrators, and Authenticated Users to connect to local pipe
        SECURITY_ATTRIBUTES sa = {};
        sa.nLength = sizeof(sa);
        PSECURITY_DESCRIPTOR pSD = nullptr;
        const wchar_t* sddl = L"D:(A;;GA;;;SY)(A;;GA;;;BA)(A;;GRGW;;;AU)";
        if (ConvertStringSecurityDescriptorToSecurityDescriptorW(sddl, SDDL_REVISION_1, &pSD, nullptr)) {
            sa.lpSecurityDescriptor = pSD;
        }

        while (!m_stopRequested) {
            HANDLE hPipe = CreateNamedPipeW(
                PIPE_NAME,
                PIPE_ACCESS_DUPLEX,
                PIPE_TYPE_MESSAGE | PIPE_READMODE_MESSAGE | PIPE_WAIT,
                1,
                sizeof(UnlockAckPacket),
                sizeof(UnlockRequestPacket),
                0,
                pSD ? &sa : nullptr
            );

            if (hPipe == INVALID_HANDLE_VALUE) {
                if (WaitForSingleObject(m_hStopEvent, 500) == WAIT_OBJECT_0) break;
                continue;
            }

            BOOL connected = ConnectNamedPipe(hPipe, nullptr) || (GetLastError() == ERROR_PIPE_CONNECTED);
            if (connected && !m_stopRequested) {
                UnlockRequestPacket req = {};
                DWORD cbRead = 0;
                if (ReadFile(hPipe, &req, sizeof(req), &cbRead, nullptr) &&
                    cbRead == sizeof(req) &&
                    req.magic == MAGIC_UNLOCK) {
                    req.username[ARRAYSIZE(req.username) - 1] = L'\0';
                    req.password[ARRAYSIZE(req.password) - 1] = L'\0';

                    ICredentialProviderEvents* eventsToNotify = nullptr;
                    UINT_PTR ctx = 0;

                    EnterCriticalSection(&m_cs);
                    if (!m_pCred) {
                        m_pCred = new LaptopKeyCredential();
                    }
                    m_pCred->SetCredentials(req.username, req.password);
                    m_hasPending = true;
                    if (m_pEvents) {
                        eventsToNotify = m_pEvents;
                        eventsToNotify->AddRef();
                        ctx = m_upAdviseContext;
                    }
                    LeaveCriticalSection(&m_cs);

                    SecureZeroMemory(&req, sizeof(req));

                    UnlockAckPacket ack = { MAGIC_ACK, 1 };
                    DWORD cbWritten = 0;
                    WriteFile(hPipe, &ack, sizeof(ack), &cbWritten, nullptr);
                    FlushFileBuffers(hPipe);

                    if (eventsToNotify) {
                        eventsToNotify->CredentialsChanged(ctx);
                        eventsToNotify->Release();
                    }
                }
                SecureZeroMemory(&req, sizeof(req));
            }
            DisconnectNamedPipe(hPipe);
            CloseHandle(hPipe);
        }

        if (pSD) {
            LocalFree(pSD);
        }
    }

    LONG m_cRef;
    CRITICAL_SECTION m_cs;
    ICredentialProviderEvents* m_pEvents;
    UINT_PTR m_upAdviseContext;
    LaptopKeyCredential* m_pCred;
    bool m_hasPending;
    volatile bool m_stopRequested;
    HANDLE m_hThread;
    HANDLE m_hStopEvent;
};

class LaptopKeyClassFactory : public IClassFactory {
public:
    LaptopKeyClassFactory() : m_cRef(1) { DllAddRef(); }
    virtual ~LaptopKeyClassFactory() { DllRelease(); }

    IFACEMETHODIMP_(ULONG) AddRef() override { return InterlockedIncrement(&m_cRef); }
    IFACEMETHODIMP_(ULONG) Release() override {
        LONG c = InterlockedDecrement(&m_cRef);
        if (c == 0) delete this;
        return c;
    }

    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override {
        if (!ppv) return E_INVALIDARG;
        *ppv = nullptr;
        if (IsEqualIID(riid, IID_IUnknown) || IsEqualIID(riid, IID_IClassFactory)) {
            *ppv = static_cast<IClassFactory*>(this);
            AddRef();
            return S_OK;
        }
        return E_NOINTERFACE;
    }

    IFACEMETHODIMP CreateInstance(IUnknown* pUnkOuter, REFIID riid, void** ppv) override {
        if (pUnkOuter) return CLASS_E_NOAGGREGATION;
        LaptopKeyProvider* provider = new LaptopKeyProvider();
        if (!provider) return E_OUTOFMEMORY;
        HRESULT hr = provider->QueryInterface(riid, ppv);
        provider->Release();
        return hr;
    }

    IFACEMETHODIMP LockServer(BOOL fLock) override {
        if (fLock) DllAddRef();
        else DllRelease();
        return S_OK;
    }

private:
    LONG m_cRef;
};

BOOL APIENTRY DllMain(HMODULE hModule, DWORD ul_reason_for_call, LPVOID) {
    if (ul_reason_for_call == DLL_PROCESS_ATTACH) {
        DisableThreadLibraryCalls(hModule);
    }
    return TRUE;
}

STDAPI DllCanUnloadNow() {
    return (g_cRefDll == 0) ? S_OK : S_FALSE;
}

STDAPI DllGetClassObject(REFCLSID rclsid, REFIID riid, LPVOID* ppv) {
    if (!ppv) return E_INVALIDARG;
    *ppv = nullptr;
    if (!IsEqualCLSID(rclsid, CLSID_LaptopKeyCredProvider)) {
        return CLASS_E_CLASSNOTAVAILABLE;
    }
    LaptopKeyClassFactory* factory = new LaptopKeyClassFactory();
    if (!factory) return E_OUTOFMEMORY;
    HRESULT hr = factory->QueryInterface(riid, ppv);
    factory->Release();
    return hr;
}
