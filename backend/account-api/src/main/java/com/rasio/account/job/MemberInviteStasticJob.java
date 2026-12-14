package com.rasio.account.job;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.web.client.RestTemplate;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberInviteStastic;
import com.rasio.shared.entity.MemberInviteStasticRank;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.service.MemberInviteStasticService;
import com.rasio.shared.service.MemberPromotionService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.account.system.CoinExchangeFactory;
import com.rasio.shared.vo.MemberPromotionStasticVO;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MemberInviteStasticJob {
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private CoinExchangeFactory coinExchangeFactory;
    @Autowired
    private RedisTemplate redisTemplate;
    @Autowired
    private MemberService memberService;
    
    @Autowired
    private MemberTransactionService memberTransactionService;
    
    @Autowired
    private MemberPromotionService memberPromotionService;
    
    @Autowired
    private MemberInviteStasticService memberInviteStatsticService;
    
    @Autowired
    private JavaMailSender javaMailSender;
    
    @Value("${spring.mail.username}")
    private String from;
    @Value("${spark.system.host}")
    private String host;
    @Value("${spark.system.name}")
    private String company;
    
	@Value("${spark.system.admins}")
    private String admins;
	
    private String serviceName = "bitrade-market";
    private Random random = new Random();
    
    /**
     * Setiap hari pukul 02.00, hitung komisi rujukan pengguna dari biaya perdagangan antar-aset (0 0 2 * * *) untuk peringkat keseluruhan
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void stasticMemberInviteAll() {
    	//Ambil waktu saat ini
    	SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    	String dateNow = df.format(new Date());
    	
    	int pageNo = 0;
    	int pageSize = 100;
    	while(true) {
    		Page<Member> members = memberService.findByPage(pageNo, pageSize);
    		List<Member> all = members.getContent();

	        if (all != null && all.size() > 0) {
	        	for(Member item : all) {
	        		if(item.getId() > 10000) {
	        			List<MemberTransaction> transactions = memberTransactionService.queryByMember(item.getId(), TransactionType.PROMOTION_AWARD);

        				BigDecimal btcTotal = BigDecimal.ZERO;
        				BigDecimal ethTotal = BigDecimal.ZERO;
        				BigDecimal usdtTotal = BigDecimal.ZERO;
        				BigDecimal estimatedTotal = BigDecimal.ZERO;
        				
	        			if(transactions != null && transactions.size() > 0) {
	        				for(MemberTransaction tItem : transactions) {
	        					if(tItem.getSymbol().equals("BTC")) {
	        						btcTotal = btcTotal.add(tItem.getAmount());
	        					}
	        					if(tItem.getSymbol().equals("ETH")) {
	        						ethTotal = ethTotal.add(tItem.getAmount());
	        					}
	        					if(tItem.getSymbol().equals("USDT")) {
	        						usdtTotal = usdtTotal.add(tItem.getAmount());
	        					}
	        				}
	        				// Hitung perkiraan total
	        				CoinExchangeFactory.ExchangeRate rateBTC = coinExchangeFactory.get("BTC");
	        				estimatedTotal = estimatedTotal.add(btcTotal.multiply(rateBTC.getUsdRate()));
	        				
	        				CoinExchangeFactory.ExchangeRate rateETH = coinExchangeFactory.get("ETH");
	        				estimatedTotal = estimatedTotal.add(ethTotal.multiply(rateETH.getUsdRate()));
	        				
	        				estimatedTotal = estimatedTotal.add(usdtTotal).setScale(2);
	        			}
        				// Perbarui atau simpan catatan
        				MemberInviteStastic mis = memberInviteStatsticService.findByMemberId(item.getId());
        				if(mis != null) {
        					mis.setUsdtReward(usdtTotal);
        					mis.setBtcReward(btcTotal);
        					mis.setEthReward(ethTotal);
        					mis.setLevelOne(item.getFirstLevel());
        					mis.setLevelTwo(item.getSecondLevel());
        					mis.setEstimatedReward(estimatedTotal);
        					mis.setStasticDate(dateNow);
        					
        					memberInviteStatsticService.save(mis);
        				}else {
        					mis = new MemberInviteStastic();
        					
        					mis.setMemberId(item.getId());
        					mis.setUserIdentify(item.getMobilePhone());
        					mis.setIsRobot(0);
        					mis.setUsdtReward(usdtTotal);
        					mis.setBtcReward(btcTotal);
        					mis.setEthReward(ethTotal);
        					mis.setLevelOne(item.getFirstLevel());
        					mis.setLevelTwo(item.getSecondLevel());
        					mis.setEstimatedReward(estimatedTotal);
        					mis.setExtraReward(BigDecimal.ZERO);
        					mis.setStasticDate(dateNow);
        					
        					memberInviteStatsticService.save(mis);
        				}
	        		}else {
	        			// Perbarui atau simpan catatan
	    				MemberInviteStastic mis = memberInviteStatsticService.findByMemberId(item.getId());
	    				if(mis != null) {
	    					int rand1 = random.nextInt(100);
	    					mis.setUsdtReward(BigDecimal.ZERO);
	    					mis.setBtcReward(BigDecimal.ZERO);
	    					mis.setEthReward(BigDecimal.ZERO);
	    					mis.setLevelOne(mis.getLevelOne() + (rand1 % 5)); // Jumlah teman rujukan tingkat 1 otomatis bertambah 0-5 orang per hari
	    					mis.setLevelTwo(mis.getLevelTwo() + (rand1 % 10)); // Jumlah teman rujukan tingkat 2 otomatis bertambah 0-10 orang per hari
	    					if(mis.getLevelOne() > 100) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(80 + (rand1 % 80)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 80 - 160
	    					}else if(mis.getLevelOne() > 80) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(70 + (rand1 % 70)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 70 - 140
	    					}else if(mis.getLevelOne() > 60) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(60 + (rand1 % 60)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 60 - 120
	    					}else if(mis.getLevelOne() > 50) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(50 + (rand1 % 50)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 50 - 100
	    					}else if(mis.getLevelOne() > 40) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(40 + (rand1 % 40)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 40 - 80
	    					}else if(mis.getLevelOne() > 30) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(30 + (rand1 % 30)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 30 - 60
	    					}else if(mis.getLevelOne() > 20) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(20 + (rand1 % 20)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 20 - 40
	    					}else if(mis.getLevelOne() > 10) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(10 + (rand1 % 10)).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // 10-20
	    					}else if(mis.getLevelOne() > 0) {
	    						mis.setEstimatedReward(mis.getEstimatedReward().add(BigDecimal.valueOf(rand1 % 10).add(BigDecimal.valueOf(random.nextDouble()).setScale(6, BigDecimal.ROUND_DOWN)))); // Nilai hadiah dalam USDT otomatis bertambah setara 0 - 10 dolar per hari
	    					}else {
	    						
	    					}
	    					mis.setStasticDate(dateNow);
	    					
	    					memberInviteStatsticService.save(mis);
	    				}else {
	    					mis = new MemberInviteStastic();
	    					
	    					mis.setMemberId(item.getId());
	    					mis.setUserIdentify(item.getMobilePhone());
	    					mis.setIsRobot(1);
	    					mis.setUsdtReward(BigDecimal.ZERO);
	    					mis.setBtcReward(BigDecimal.ZERO);
	    					mis.setEthReward(BigDecimal.ZERO);
	    					mis.setLevelOne(0);
	    					mis.setLevelTwo(0);
	    					mis.setEstimatedReward(BigDecimal.ZERO);
	    					mis.setExtraReward(BigDecimal.ZERO);
	    					mis.setStasticDate(dateNow);
	    					
	    					memberInviteStatsticService.save(mis);
	    				}
	        		}
	        	}
	        	
	        	pageNo++;
	        }else {
	        	break;
	        }
    	}

        int top = 20;
        List<MemberInviteStastic> topRewardList = memberInviteStatsticService.topRewardAmount(top);
    	List<MemberInviteStastic> topInviteList = memberInviteStatsticService.topInviteCount(top);
    	
    	// Kirim notifikasi email
		String[] adminList = admins.split(",");
		for(int i = 0; i < adminList.length; i++) {
			try {
				sendEmailMsg(adminList[i], topRewardList, topInviteList, "Peringkat Mitra Promosi (Keseluruhan)");
			} catch (MessagingException e) {
				e.printStackTrace();
			} catch (IOException e) {
				e.printStackTrace();
			} catch (TemplateException e) {
				e.printStackTrace();
			}
		}
    }
    
    /**
     * Peringkat harian
     */
    //@Scheduled(cron="0 0 2 * * *")
    public void stasticMemberInviteDay() {
    	// SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    	
    	Date cTime = new Date();
    	Calendar calendar = Calendar.getInstance();
        calendar.setTime(cTime);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        Date endDate = calendar.getTime();

        Calendar calendar2 = Calendar.getInstance();
        Date yd = new Date(cTime.getTime() - 24 * 3600 * 1000);
        calendar2.setTime(yd);
        calendar2.set(Calendar.HOUR_OF_DAY, 0);
        calendar2.set(Calendar.MINUTE, 0);
        calendar2.set(Calendar.SECOND, 0);
        
        Date startDate = calendar2.getTime();

    	List<MemberPromotionStasticVO> result = memberPromotionService.getDateRangeRank(0, startDate, endDate, 20);
    	List<MemberInviteStasticRank> allList = new ArrayList<MemberInviteStasticRank>();
    	
    	for(MemberPromotionStasticVO vo : result) {
    		MemberInviteStasticRank misr = new MemberInviteStasticRank();
    		misr.setLevelOne(vo.getCount());
    		misr.setLevelTwo(0);
    		misr.setMemberId(vo.getInviterId());
    		misr.setStasticDate(endDate);
    		misr.setType(0);// 0 menandakan DAY
    		Member m = memberService.findOne(vo.getInviterId());
    		misr.setUserIdentify(m.getMobilePhone());
    		// Jika ID lebih dari 10000, berarti bukan bot
    		if(m.getId().compareTo(Long.valueOf(10000)) >= 0) {
    			misr.setIsRobot(0);
    		}else {
    			misr.setIsRobot(1);
    		}
    		misr = memberInviteStatsticService.saveRank(misr);
    		
    		allList.add(misr);
    	}
    	
    	// Kirim notifikasi email
		String[] adminList = admins.split(",");
		for(int i = 0; i < adminList.length; i++) {
			try {
				sendEmailMsg(adminList[i], allList, "Peringkat Mitra Promosi (Harian)");
			} catch (MessagingException e) {
				e.printStackTrace();
			} catch (IOException e) {
				e.printStackTrace();
			} catch (TemplateException e) {
				e.printStackTrace();
			}
		}
    }
    
    /**
     * Peringkat mingguan (dihitung setiap Senin pukul 02.30)
     */
    @Scheduled(cron="0 30 2 ? * MON")
    public void stasticMemberInviteWeek() {
    	Date cTime = new Date();
    	Calendar calendar = Calendar.getInstance();
        calendar.setTime(cTime);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        Date endDate = calendar.getTime();

        Calendar calendar2 = Calendar.getInstance();
        Date yd = new Date(cTime.getTime() - 7 * 24 * 3600 * 1000);
        calendar2.setTime(yd);
        calendar2.set(Calendar.HOUR, 0);
        calendar2.set(Calendar.MINUTE, 0);
        calendar2.set(Calendar.SECOND, 0);
        
        Date startDate = calendar2.getTime();
        
        List<MemberPromotionStasticVO> result = memberPromotionService.getDateRangeRank(0, startDate, endDate, 20);
    	
        List<MemberInviteStasticRank> allList = new ArrayList<MemberInviteStasticRank>();
    	for(MemberPromotionStasticVO vo : result) {
    		MemberInviteStasticRank misr = new MemberInviteStasticRank();
    		misr.setLevelOne(vo.getCount());
    		misr.setLevelTwo(0);
    		misr.setMemberId(vo.getInviterId());
    		misr.setStasticDate(endDate);
    		misr.setType(1);// 1 menandakan WEEK
    		Member m = memberService.findOne(vo.getInviterId());
    		misr.setUserIdentify(m.getMobilePhone());
    		// Jika ID lebih dari 10000, berarti bukan bot
    		if(m.getId().compareTo(Long.valueOf(10000)) >= 0) {
    			misr.setIsRobot(0);
    		}else {
    			misr.setIsRobot(1);
    		}
    		misr = memberInviteStatsticService.saveRank(misr);
    		
    		allList.add(misr);
    	}
    	
    	// Kirim notifikasi email
		String[] adminList = admins.split(",");
		for(int i = 0; i < adminList.length; i++) {
			try {
				sendEmailMsg(adminList[i], allList, "Peringkat Mitra Promosi (Mingguan)");
			} catch (MessagingException e) {
				e.printStackTrace();
			} catch (IOException e) {
				e.printStackTrace();
			} catch (TemplateException e) {
				e.printStackTrace();
			}
		}
    }
    
    /**
     * Peringkat bulanan (dihitung pada tanggal 1 setiap bulan pukul 03.00)
     */
    @Scheduled(cron="0 0 3 1 * ?")
    public void stasticMemberInviteMonth() {
    	Date cTime = new Date();
    	
    	Calendar calendar = Calendar.getInstance();
    	calendar.add(Calendar.MONTH, 0);
    	calendar.set(Calendar.DAY_OF_MONTH,1);//1: Hari pertama bulan ini
    	calendar.set(Calendar.HOUR_OF_DAY, 0);
    	calendar.set(Calendar.MINUTE, 0);
    	calendar.set(Calendar.SECOND, 0);
    	Date endDate = calendar.getTime();

        Calendar calendar2 = Calendar.getInstance();
        calendar2.add(Calendar.MONTH, -1); // Hari pertama bulan lalu
        calendar2.set(Calendar.DAY_OF_MONTH, 1);
        calendar2.set(Calendar.HOUR_OF_DAY, 0);
        calendar2.set(Calendar.MINUTE, 0);
        calendar2.set(Calendar.SECOND, 0);
        
        Date startDate = calendar2.getTime();
        
        List<MemberPromotionStasticVO> result = memberPromotionService.getDateRangeRank(0, startDate, endDate, 20);
    	
        List<MemberInviteStasticRank> allList = new ArrayList<MemberInviteStasticRank>();
    	for(MemberPromotionStasticVO vo : result) {
    		MemberInviteStasticRank misr = new MemberInviteStasticRank();
    		misr.setLevelOne(vo.getCount());
    		misr.setLevelTwo(0);
    		misr.setMemberId(vo.getInviterId());
    		misr.setStasticDate(endDate);
    		misr.setType(2);// 1 menandakan Month
    		Member m = memberService.findOne(vo.getInviterId());
    		misr.setUserIdentify(m.getMobilePhone());
    		// Jika ID lebih dari 10000, berarti bukan bot
    		if(m.getId().compareTo(Long.valueOf(10000)) >= 0) {
    			misr.setIsRobot(0);
    		}else {
    			misr.setIsRobot(1);
    		}
    		misr = memberInviteStatsticService.saveRank(misr);
    		
    		allList.add(misr);
    	}
    	
    	// Kirim notifikasi email
		String[] adminList = admins.split(",");
		for(int i = 0; i < adminList.length; i++) {
			try {
				sendEmailMsg(adminList[i], allList, "Peringkat Mitra Promosi (Mingguan)");
			} catch (MessagingException e) {
				e.printStackTrace();
			} catch (IOException e) {
				e.printStackTrace();
			} catch (TemplateException e) {
				e.printStackTrace();
			}
		}
    }
    
    /**
     * Sinkronkan peringkat ke Redis setiap hari pukul 08.00
     */
    @Scheduled(cron="0 0 8 * * *") 
    public void staticSync(){
    	// Sinkronkan peringkat keseluruhan ke Redis
    	ValueOperations valueOperations = redisTemplate.opsForValue();
    	int top = 20;
    	JSONObject resultObj = new JSONObject();
    	List<MemberInviteStastic> topReward = memberInviteStatsticService.topRewardAmount(top);
    	List<MemberInviteStastic> topInvite = memberInviteStatsticService.topInviteCount(top);
    	for(MemberInviteStastic item1 : topReward) {
    		item1.setUserIdentify(item1.getUserIdentify().substring(0, 3) + "****" + item1.getUserIdentify().substring(item1.getUserIdentify().length() - 4,  item1.getUserIdentify().length()));
    	}
    	
    	for(MemberInviteStastic item2 : topInvite) {
    		item2.setUserIdentify(item2.getUserIdentify().substring(0, 3) + "****" + item2.getUserIdentify().substring(item2.getUserIdentify().length() - 4,  item2.getUserIdentify().length()));
    	}
    	resultObj.put("topreward", topReward);
    	resultObj.put("topinvite", topInvite);
    	valueOperations.set(SysConstant.MEMBER_PROMOTION_TOP_RANK+top, resultObj, SysConstant.MEMBER_PROMOTION_TOP_RANK_EXPIRE_TIME, TimeUnit.SECONDS);
    }
    
    @Async
    public void sendEmailMsg(String email, 
    						 List<MemberInviteStastic> topRewardList,
    						 List<MemberInviteStastic> topInviteList,
    						 String subject) throws MessagingException, IOException, TemplateException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = null;
        helper = new MimeMessageHelper(mimeMessage, true);
        helper.setFrom(from);
        helper.setTo(email);
        helper.setSubject(company + "-" + subject);
        Map<String, Object> model = new HashMap<>(16);
        model.put("topRewardList", topRewardList);
        model.put("topInviteList", topInviteList);
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_26);
        cfg.setClassForTemplateLoading(this.getClass(), "/templates");
        Template template = cfg.getTemplate("promotionStastic.ftl");
        String html = FreeMarkerTemplateUtils.processTemplateIntoString(template, model);
        helper.setText(html, true);

        //Kirim email
        javaMailSender.send(mimeMessage);
    }

    @Async
    public void sendEmailMsg(String email, 
    						 List<MemberInviteStasticRank> topInviteList,
    						 String subject) throws MessagingException, IOException, TemplateException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = null;
        helper = new MimeMessageHelper(mimeMessage, true);
        helper.setFrom(from);
        helper.setTo(email);
        helper.setSubject(company + "-" + subject);
        Map<String, Object> model = new HashMap<>(16);
        model.put("topInviteList", topInviteList);
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_26);
        cfg.setClassForTemplateLoading(this.getClass(), "/templates");
        Template template = cfg.getTemplate("promotionStasticRank.ftl");
        String html = FreeMarkerTemplateUtils.processTemplateIntoString(template, model);
        helper.setText(html, true);

        //Kirim email
        javaMailSender.send(mimeMessage);
    }

}
