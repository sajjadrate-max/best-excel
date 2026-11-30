package com.bestexcel.app;

import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Thin WebView wrapper around the Best Excel website -- loads the live
 * site, supports file uploads (for any file inputs the site may use),
 * opens external links (e.g. WhatsApp, tel:, mailto:) outside the
 * WebView, and handles the hardware back button like a normal browser
 * history stack.
 *
 * Also hosts a small native "uninstall protection" toggle (see
 * BestExcelDeviceAdminReceiver) -- this is NOT part of the web content,
 * it's a plain Android button overlaid on top of the page.
 */
public class MainActivity extends AppCompatActivity {

    // اصل سائٹ — یہی لوڈ ہوگی، اسی ڈومین کے لنک WebView کے اندر ہی کھلیں
    // گے، باقی سب (واٹس ایپ وغیرہ) باہر۔
    private static final String SITE_URL = "https://sajjadrate-max.github.io/best-excel/best-excel.html";
    private static final String SITE_HOST = "sajjadrate-max.github.io";
    // ویب سائٹ کی JS اس سٹرنگ کو navigator.userAgent میں دیکھ کر پہچانتی ہے
    // کہ صفحہ انسٹال شدہ ایپ کے اندر کھلا ہے — تب "Android ایپ ڈاؤن لوڈ
    // کریں" والا ڈبہ خودکار چھپ جاتا ہے (best-excel.html دیکھیں)۔
    private static final String APP_USER_AGENT_SUFFIX = " BestExcelApp/1.0";

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private ActivityResultLauncher<Intent> fileChooserLauncher;
    private Button protectionToggleBtn;
    private DevicePolicyManager devicePolicyManager;
    private ComponentName adminComponent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        devicePolicyManager = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, BestExcelDeviceAdminReceiver.class);

        ProgressBar progressBar = findViewById(R.id.progressBar);
        webView = findViewById(R.id.webView);
        protectionToggleBtn = findViewById(R.id.protectionToggleBtn);

        fileChooserLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (filePathCallback == null) return;
                    Uri[] results = null;
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        String dataString = result.getData().getDataString();
                        if (dataString != null) {
                            results = new Uri[]{Uri.parse(dataString)};
                        } else if (result.getData().getClipData() != null) {
                            int count = result.getData().getClipData().getItemCount();
                            results = new Uri[count];
                            for (int i = 0; i < count; i++) {
                                results[i] = result.getData().getClipData().getItemAt(i).getUri();
                            }
                        }
                    }
                    filePathCallback.onReceiveValue(results);
                    filePathCallback = null;
                });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUserAgentString(settings.getUserAgentString() + APP_USER_AGENT_SUFFIX);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                String scheme = uri.getScheme();
                boolean isOwnSite = SITE_HOST.equals(host)
                        && ("http".equals(scheme) || "https".equals(scheme));
                if (isOwnSite) {
                    return false; // let the WebView itself load it
                }
                // باہر کا لنک (Whatsapp، tel:، mailto: وغیرہ) — فون کی اپنی
                // ایپ میں کھولیں، WebView کے اندر نہیں۔
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "یہ لنک کھولنے کے لیے کوئی ایپ نہیں ملی۔", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? android.view.View.GONE : android.view.View.VISIBLE);
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = params.createIntent();
                try {
                    fileChooserLauncher.launch(intent);
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "فائل منتخب کرنے کے لیے کوئی ایپ نہیں ملی۔", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(SITE_URL);
        }

        protectionToggleBtn.setOnClickListener(v -> onProtectionToggleClicked());
        updateProtectionButtonLabel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateProtectionButtonLabel();
    }

    private boolean isProtectionActive() {
        return devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponent);
    }

    private void updateProtectionButtonLabel() {
        protectionToggleBtn.setText(isProtectionActive() ? R.string.protection_on : R.string.protection_off);
    }

    private void onProtectionToggleClicked() {
        if (isProtectionActive()) {
            devicePolicyManager.removeActiveAdmin(adminComponent);
            updateProtectionButtonLabel();
            Toast.makeText(this, "حفاظت بند کر دی گئی — اب ایپ uninstall ہو سکتی ہے۔", Toast.LENGTH_LONG).show();
        } else {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.protection_explain));
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "یہ فون یہ فیچر سپورٹ نہیں کرتا۔", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
