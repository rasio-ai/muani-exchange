package com.rasio.shared.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import com.rasio.shared.util.CaptchaUtil;

import javax.imageio.ImageIO;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Random;

@Controller
public class CaptchaController extends BaseController {
	//Sumber karakter
	private String text = "0123456789abcdefghijklmnopqrstuvwxyz";
	private int length = 4;
	private int width = 200;
	private int height = 64;
	private Font font = new Font("Arial", Font.ITALIC | Font.BOLD, (int)(height*0.8));
	private boolean crossLine = false;
	private boolean twistImage = true;
	
	public String getText() {
		return text;
	}
	
	public int getLength() {
		return length;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public void setText(String text) {
		this.text = text;
	}

	public void setLength(int length) {
		this.length = length;
	}

	public void setWidth(int width) {
		this.width = width;
	}

	public void setHeight(int height) {
		this.height = height;
	}

	
	/**
	 * Minta pembuatan CAPTCHA gambar
	 * @throws IOException
	 */
	@RequestMapping("/captcha")
	public void genCaptcha(HttpServletRequest request, HttpServletResponse response) throws IOException {
		// Buat gambar di memori
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		// Ambil konteks grafis
		Graphics g = image.getGraphics();
		// Buat instans kelas penghasil angka acak
		Random random = new Random();
		// Atur warna latar belakang
		g.setColor(new Color(255, 255, 255));
		g.fillRect(0, 0, width, height);
		// Atur font
		g.setFont(font);
		// Ambil kode verifikasi yang dihasilkan secara acak
		String sRand = "";
		//Koordinat X teks
		int codeX = width/(length+1);
		for (int i = 0; i < length; i++) {
			String rand = String.valueOf(getRandomText());
			sRand += rand;
			//Tampilkan kode verifikasi pada gambar
			g.setColor(getRandColor(100, 150));// Warna yang dihasilkan oleh pemanggilan fungsi sama
			g.drawString(rand, codeX * i + 10, height-20);
		}
		// Buat garis pengganggu
		if (crossLine) {
			for (int i = 0; i < (random.nextInt(5) + 5); i++) {
				g.setColor(new Color(random.nextInt(255) + 1, random.nextInt(255) + 1, random.nextInt(255) + 1));
				g.drawLine(random.nextInt(width), random.nextInt(height), random.nextInt(width),
						random.nextInt(height));
			}
		}
		if(twistImage){
			image = twistImage(image);
		}
		String pageId = request(request,"cid");
		String key = "CAPTCHA_" + pageId;
		// Simpan kode verifikasi dalam SESSION dengan nilai KEY halaman sebagai kuncinya
		HttpSession session = request.getSession();
		session.setAttribute(key, sRand);
		session.setAttribute(key + "_time", System.currentTimeMillis());

		// Finalisasi gambar
		g.dispose();
		ServletOutputStream responseOutputStream = response.getOutputStream();
		// Tampilkan gambar pada halaman
		ImageIO.write(image, "JPEG", responseOutputStream);
		// Tutup aliran masukan di bawah ini!
		response.setHeader("Cache-Control", "no-store");
		response.setHeader("Pragma", "no-cache");
		response.setDateHeader("Expires", 0);
		responseOutputStream.flush();
		responseOutputStream.close();
	}
	
	/** 
     *  
     * @Description: Distorsi gambar dengan gelombang sinus (Wave)
     * @return BufferedImage 
     */ 
    private BufferedImage twistImage(BufferedImage buffImg) {
    	Random random = new Random();
        double dMultValue = random.nextInt(10) + 5;// Pengali amplitudo gelombang. Semakin besar nilainya, semakin kuat distorsinya. Biasanya 3.  
        double dPhase = random.nextInt(6);// Fase awal gelombang, dengan rentang nilai (0-2＊PI)
        BufferedImage destBi = new BufferedImage(buffImg.getWidth(),  
                buffImg.getHeight(), BufferedImage.TYPE_INT_RGB); 
        Graphics g = destBi.getGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, buffImg.getWidth(), buffImg.getHeight());
        for (int i = 0; i < destBi.getWidth(); i++) {  
            for (int j = 0; j < destBi.getHeight(); j++) {  
                int nOldX = getXPosition4Twist(dPhase, dMultValue,destBi.getHeight(), i, j);  
                int nOldY = j;
                if (nOldX >= 0 && nOldX < destBi.getWidth() && nOldY >= 0 
                        && nOldY < destBi.getHeight()) {
                    destBi.setRGB(nOldX, nOldY, buffImg.getRGB(i, j));  
                }
            }
        }
        return destBi;  
    }
   
    /** 
     *  
     * @Description: Ambil posisi pada sumbu x setelah distorsi 
     * @param dPhase 
     * @param dMultValue 
     * @param height 
     * @param xPosition 
     * @param yPosition 
     * @return int 
     */ 
    private int getXPosition4Twist(double dPhase, double dMultValue,  
            int height, int xPosition, int yPosition) {  
        double PI = 3.1415926535897932384626433832799; // Semakin besar nilai ini, semakin kuat distorsinya  
        double dx = (double) (PI * yPosition) / height + dPhase;  
        double dy = Math.sin(dx);  
        return xPosition + (int) (dy * dMultValue);  
    }  
    
	public Font getFont() {
		return font;
	}

	public void setFont(Font font) {
		this.font = font;
	}

	char getRandomText() {
		Random random = new Random();
		return text.charAt(random.nextInt(text.length()));
	}

	/**
	 * Ambil warna acak dalam rentang yang ditentukan
	 * 
	 * @param fc
	 * @param bc
	 * @return
	 */
	Color getRandColor(int fc, int bc) {
		Random random = new Random();
		if (fc > 255) {
			fc = 255;
		}
		if (bc > 255) {
			bc = 255;
		}
		int r = fc + random.nextInt(bc - fc);
		int g = fc + random.nextInt(bc - fc);
		int b = fc + random.nextInt(bc - fc);
		return new Color(r, g, b);
	}
}
