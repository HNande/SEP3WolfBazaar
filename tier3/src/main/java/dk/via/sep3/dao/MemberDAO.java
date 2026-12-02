package dk.via.sep3.dao;

import dk.via.sep3.entities.Member;
import dk.via.sep3.repository.MemberRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class MemberDAO {

    private final MemberRepository memberRepository;

    public MemberDAO(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public boolean existsByUsername(String username) {
        return memberRepository.existsByUsername(username);
    }

    public Member save(Member member) {
        return memberRepository.save(member);
    }

    public Optional<Member> findByUsernameAndPassword(String username, String password) {
        return memberRepository.findByUsernameAndPassword(username, password);
    }

    public Optional<Member> findById(int memberId) {
        return memberRepository.findById(memberId);
    }
}