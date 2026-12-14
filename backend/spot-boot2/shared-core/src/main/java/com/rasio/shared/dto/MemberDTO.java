package com.rasio.shared.dto;

import lombok.Data;

import java.util.List;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;

@Data
public class MemberDTO {

    private Member member ;

    private List<MemberWallet> list ;

}
