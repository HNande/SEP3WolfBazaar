package dk.via.sep3.service;

import jakarta.transaction.Transactional;
import dk.via.sep3.dao.MemberDAO;
import dk.via.sep3.entities.Member;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class DataMemberService {

    private final MemberDAO memberDAO;

    public DataMemberService(MemberDAO memberDAO) {
        this.memberDAO = memberDAO;
    }

    @Transactional
    public Optional<Member> addMember(String firstName, String lastName, String username, String password, String email)
    {
        if(memberDAO.existsByUsername(username)) {
            return Optional.empty();
        }

        Member newMember = new Member(firstName,lastName,username,password,email);
        memberDAO.save(newMember);
        return Optional.of(newMember);
    }

    public Optional<Member> login(String username, String password) {
        return memberDAO.findByUsernameAndPassword(username, password);
    }

    public Optional<Member> getMember(int memberId) {
        return memberDAO.findById(memberId);
    }
}
