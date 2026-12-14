package com.rasio.shared.moduyun;

public class SmsVoiceVerifyCodeSenderResult {

/*
{
    "result": 0, //0 berarti berhasil, selain 0 berarti gagal
    "errmsg": "", //Rincian kesalahan jika result bukan 0
    "ext": "some msg", //Kolom opsional berisi data sesi pengguna; server Kewail mengembalikannya tanpa perubahan dalam respons
    "callid": "xxxx" //ID pengiriman ini
}

*/
	public int result;
	public String errmsg;
	public String ext = "";
	public String callid;

	public String toString() {
		if (0 == result) {
			return String.format(
					"SmsVoiceVerifyCodeSenderResult\nresult %d\nerrmsg %s\next %s\ncallid %s",
					result, errmsg, ext, callid);
		} else {
			return String.format(
					"SmsVoiceVerifyCodeSenderResult\nresult %d\nerrmsg %s\next %s",
					result, errmsg, ext);
		}
	}
}
